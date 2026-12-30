package com.seatrush.common.messaging;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Kafka delivers at least once. Consumers call this first so that a redelivered message is applied only once. */
@Component
public class Inbox {
    private final JdbcClient jdbc;

    Inbox(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Returns true the first time a message is seen. Rolls back with the caller, so a failed handler is retried. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean firstDelivery(String eventId) {
        return jdbc.sql("insert into processed_message (event_id) values (:id) on conflict do nothing")
                .param("id", UUID.fromString(eventId)).update() == 1;
    }
}
