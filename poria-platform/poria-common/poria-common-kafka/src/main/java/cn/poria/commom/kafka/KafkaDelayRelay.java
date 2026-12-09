package cn.poria.commom.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.errors.InvalidTopicException;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.redisson.api.RBlockingQueue;
import org.redisson.api.RDelayedQueue;
import org.redisson.api.RList;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.AcknowledgingMessageListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.JacksonUtils;
import org.springframework.kafka.support.SendResult;
import org.springframework.messaging.converter.MessageConversionException;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

/** 把 Kafka 延时消息交给 Redis 等待，到期后转发到目标主题。 */
@Slf4j
final class KafkaDelayRelay implements AcknowledgingMessageListener<String, String>, AutoCloseable {

    static final String TOPIC = "PORIA_DELAY_QUEUE";
    static final String TARGET = "targetTopic";
    static final String DELAY = "delaySeconds";
    static final String DUE = "poriaDeliverAt";

    private static final int BATCH_SIZE = 100;

    private final KafkaTemplate<String, String> template;
    private final Clock clock;
    private final ObjectMapper json = JacksonUtils.enhancedObjectMapper();
    private final RDelayedQueue<String> delayed;
    private final RList<String> ready;
    private final RLock forwardLock;

    KafkaDelayRelay(RedissonClient redis, KafkaTemplate<String, String> template, String queueName, Clock clock) {
        this.template = template;
        this.clock = clock;
        RBlockingQueue<String> queue = redis.getBlockingQueue(queueName, StringCodec.INSTANCE);
        // 就绪队列是同一个 Redis List。用 range 分批读取，Kafka 确认后才移除对应记录。
        this.ready = redis.getList(queueName, StringCodec.INSTANCE);
        this.forwardLock = redis.getLock(queueName + ":forward-lock");
        this.delayed = redis.getDelayedQueue(queue);
    }

    @Override
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) {
        String target = header(record, TARGET);
        if (TOPIC.equals(target)) {
            throw new InvalidTopicException("延时消息不能转发回延时队列自身");
        }
        long dueAt;
        try {
            dueAt = record.headers().lastHeader(DUE) != null ? Long.parseLong(header(record, DUE))
                    : Math.addExact(record.timestamp(), Math.multiplyExact(Long.parseLong(header(record, DELAY)), 1000L));
        } catch (NumberFormatException | ArithmeticException ex) {
            throw new MessageConversionException("延时消息的到期时间无效", ex);
        }

        RecordHeaders headers = new RecordHeaders(record.headers());
        headers.remove(DUE).remove(DELAY).remove(TARGET);
        List<StoredHeader> userHeaders = new ArrayList<>();
        headers.forEach(h -> userHeaders.add(new StoredHeader(h.key(), h.value())));
        // 源位置区分内容完全相同的两条消息。
        PendingMessage message = new PendingMessage(record.partition() + ":" + record.offset(),
                target, record.key(), record.value(), userHeaders);
        try {
            String stored = json.writeValueAsString(message);
            long now = clock.millis();
            delayed.offer(stored, Math.max(dueAt, now) - now, TimeUnit.MILLISECONDS);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("无法序列化待发消息", ex);
        }
        acknowledgment.acknowledge();
    }

    void forwardReady() {
        int remaining = ready.size();
        if (remaining == 0 || !forwardLock.tryLock()) {
            return;
        }
        try {
            int retained = 0;
            while (remaining > 0) {
                int count = Math.min(remaining, BATCH_SIZE);
                List<String> batch = ready.range(retained, retained + count - 1);
                if (batch.isEmpty()) {
                    break;
                }
                for (String stored : batch) {
                    if (Thread.currentThread().isInterrupted()) {
                        return;
                    }
                    if (forward(stored)) {
                        ready.remove(stored, 1);
                    } else {
                        // 失败记录留到下轮重试，本轮继续处理后续记录。
                        retained++;
                    }
                }
                remaining -= batch.size();
            }
        } finally {
            forwardLock.unlock();
        }
    }

    private boolean forward(String stored) {
        PendingMessage message;
        try {
            message = json.readValue(stored, PendingMessage.class);
        } catch (JsonProcessingException ex) {
            log.error("Redis 中的延时消息无法解析，已保留该条记录", ex);
            return false;
        }
        if (message == null) {
            log.error("Redis 中的延时记录为空，已保留该条记录");
            return false;
        }
        try {
            ProducerRecord<String, String> record = new ProducerRecord<>(message.targetTopic(), message.key(), message.content());
            if (message.headers() != null) {
                message.headers().forEach(h -> record.headers().add(h.name(), h.value()));
            }
            sendConfirmed(template, record).get();
            return true;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException | RuntimeException ex) {
            if (NestedExceptionUtils.getMostSpecificCause(ex) instanceof InvalidTopicException) {
                log.error("延时消息目标主题无效，跳过该条记录，来源={}，主题={}", message.id(), message.targetTopic(), ex);
                return true;
            }
            log.warn("延时消息转发失败，保留至下轮重试，来源={}，主题={}", message.id(), message.targetTopic(), ex);
            return false;
        }
    }

    static CompletableFuture<SendResult<String, String>> sendConfirmed(
            KafkaTemplate<String, String> template, ProducerRecord<String, String> record) {
        CompletableFuture<SendResult<String, String>> result;
        if (template.isTransactional() && !template.isAllowNonTransactional() && !template.inTransaction()) {
            result = template.executeInTransaction(operations -> operations.send(record));
        } else {
            result = template.send(record);
        }
        return result.thenApply(sent -> {
            if (!sent.getRecordMetadata().hasOffset()) {
                throw new IllegalStateException("Kafka 延时发送需要生产者开启写入确认，acks 不能为 0");
            }
            return sent;
        });
    }

    private static String header(ConsumerRecord<String, String> record, String name) {
        Header header = record.headers().lastHeader(name);
        if (header == null || header.value() == null) {
            throw new MessageConversionException("延时消息缺少消息头 " + name);
        }
        return new String(header.value(), StandardCharsets.UTF_8);
    }

    @Override
    public void close() {
        // 注销本实例的 Redisson 转移任务，待发数据保留在 Redis。
        delayed.destroy();
    }

    private record PendingMessage(String id, String targetTopic, String key, String content, List<StoredHeader> headers) {}

    private record StoredHeader(String name, byte[] value) {}
}
