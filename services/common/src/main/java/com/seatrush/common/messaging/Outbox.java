package com.seatrush.common.messaging;

import com.seatrush.common.events.DomainEvent;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

/**
 * Transactional outbox. The message is stored in the same transaction as the state change that caused it, so a
 * crash can never leave the database and Kafka disagreeing. {@link OutboxRelay} ships the rows afterwards.
 */
@Component
public class Outbox {
    private final JdbcClient jdbc;
    private final JsonMapper json;

    Outbox(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(String topic, UUID key, DomainEvent event) {
        jdbc.sql("""
                        insert into outbox_event (event_id, topic, message_key, event_type, payload)
                        values (:id, :topic, :key, :type, :payload)""")
                .param("id", UUID.randomUUID())
                .param("topic", topic)
                .param("key", key.toString())
                .param("type", event.getClass().getSimpleName())
                .param("payload", json.writeValueAsString(event))
                .update();
    }
}
