package cn.poria.commom.kafka;

import cn.hutool.core.date.DateField;
import cn.hutool.core.date.DateUtil;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.concurrent.CompletableFuture;

/** 使用项目配置的 KafkaTemplate 发送普通消息和延时消息。 */
public class KafkaUtil {

    /** @deprecated 请通过依赖注入取得所需的 KafkaTemplate。 */
    @Deprecated
    public static volatile KafkaTemplate<String, String> kafkaTemplate;

    /** 立即发送，由 Kafka 选择分区。 */
    public static void send(String topic, String message) {
        send(topic, null, message);
    }

    /** 立即发送，按指定的 key 选择分区。 */
    public static void send(String topic, String key, String message) {
        sendRecord(KafkaAutoConfiguration.defaultTemplate(), new ProducerRecord<>(topic, key, message));
    }

    /** 回执只确认消息已写入 Kafka 延时主题，已有事务时随事务提交。 */
    public static CompletableFuture<SendResult<String, String>> sendDelayed(
            String topic, String message, DateField dateField, int offset) {
        KafkaDelayRelay.validateTarget(topic);
        long now = System.currentTimeMillis();
        long deliverAt = DateUtil.offset(new Date(now), dateField, offset).getTime();
        if (deliverAt <= now) {
            throw new IllegalArgumentException("延时时间必须大于零");
        }

        long delaySeconds = Math.ceilDiv(deliverAt - now, 1000L);
        ProducerRecord<String, String> record = new ProducerRecord<>(KafkaDelayRelay.TOPIC, message);
        record.headers().add(KafkaDelayRelay.TARGET, topic.getBytes(StandardCharsets.UTF_8));
        record.headers().add(KafkaDelayRelay.DELAY, Long.toString(delaySeconds).getBytes(StandardCharsets.UTF_8));
        record.headers().add(KafkaDelayRelay.DUE, Long.toString(deliverAt).getBytes(StandardCharsets.UTF_8));
        return sendConfirmed(KafkaAutoConfiguration.defaultTemplate(), record);
    }

    /** 延时入队和到期转发都要拿到 Kafka 写入确认。 */
    static CompletableFuture<SendResult<String, String>> sendConfirmed(
            KafkaTemplate<String, String> template, ProducerRecord<String, String> record) {
        return sendRecord(template, record).thenApply(sent -> {
            if (!sent.getRecordMetadata().hasOffset()) {
                throw new IllegalStateException("Kafka 延时发送需要生产者开启写入确认，acks 不能为 0");
            }
            return sent;
        });
    }

    private static CompletableFuture<SendResult<String, String>> sendRecord(
            KafkaTemplate<String, String> template, ProducerRecord<String, String> record) {
        // 已有事务时直接复用。仅当模板强制使用事务且当前没有事务时单独开启。
        if (template.isTransactional() && !template.isAllowNonTransactional() && !template.inTransaction()) {
            return template.executeInTransaction(operations -> operations.send(record));
        }
        return template.send(record);
    }
}
