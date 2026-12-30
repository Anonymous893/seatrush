package com.seatrush.common.messaging;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Ships outbox rows to Kafka with at-least-once delivery. {@code skip locked} lets several replicas run the relay
 * without publishing the same batch twice.
 */
@Component
public class OutboxRelay {
    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final JdbcClient jdbc;
    private final KafkaTemplate<String, String> kafka;

    OutboxRelay(JdbcClient jdbc, KafkaTemplate<String, String> kafka) {
        this.jdbc = jdbc;
        this.kafka = kafka;
    }

    private record Row(long id, String eventId, String topic, String messageKey, String eventType, String payload) {}

    @Scheduled(fixedDelayString = "${seatrush.outbox.poll-interval:250ms}")
    @Transactional
    public void relay() throws Exception {
        List<Row> rows = jdbc.sql("""
                select id, event_id::text as event_id, topic, message_key, event_type, payload from outbox_event
                where published_at is null order by id limit 200 for update skip locked""").query(Row.class).list();
        if (rows.isEmpty()) {
            return;
        }
        CompletableFuture<?>[] sends = rows.stream().map(row -> {
            var message = new ProducerRecord<>(row.topic(), row.messageKey(), row.payload());
            message.headers()
                    .add(MessageHeaders.EVENT_ID, row.eventId().getBytes(StandardCharsets.UTF_8))
                    .add(MessageHeaders.EVENT_TYPE, row.eventType().getBytes(StandardCharsets.UTF_8));
            return kafka.send(message);
        }).toArray(CompletableFuture[]::new);
        // A failed send rolls the transaction back, so the whole batch is retried on the next tick.
        CompletableFuture.allOf(sends).get(20, TimeUnit.SECONDS);
        jdbc.sql("update outbox_event set published_at = now() where id in (:ids)")
                .param("ids", rows.stream().map(Row::id).toList()).update();
        log.debug("Relayed {} outbox messages", rows.size());
    }

    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    @Transactional
    public void purge() {
        jdbc.sql("delete from outbox_event where published_at < now() - interval '7 days'").update();
        jdbc.sql("delete from processed_message where processed_at < now() - interval '30 days'").update();
    }
}
