package cn.poria.commom.kafka;

import cn.hutool.core.date.DateField;
import cn.hutool.core.date.DateUtil;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.concurrent.CompletableFuture;

/** Kafka 普通发送和延时发送工具。 */
public class KafkaUtil {

    /** @deprecated 请通过依赖注入取得所需的 KafkaTemplate。 */
    @Deprecated
    public static volatile KafkaTemplate<String, String> kafkaTemplate;

    /** 立即发送，由 Kafka 选择分区。 */
    public static void send(String topic, String message) {
        KafkaAutoConfiguration.defaultTemplate().send(topic, message);
    }

    /** 立即发送，按指定的 key 选择分区。 */
    public static void send(String topic, String key, String message) {
        KafkaAutoConfiguration.defaultTemplate().send(topic, key, message);
    }

    /** 按指定时间单位延时发送。回执确认已写入延时队列，调用方有事务时随事务提交。 */
    public static CompletableFuture<SendResult<String, String>> sendDelayed(
            String topic, String message, DateField dateField, int offset) {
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
        return KafkaDelayRelay.sendConfirmed(KafkaAutoConfiguration.defaultTemplate(), record);
    }
}
