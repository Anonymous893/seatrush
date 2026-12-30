package com.seatrush.bookings;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;

/**
 * Pushes seat changes to every open seat map. Changes travel through Redis pub/sub because the browsers watching an
 * event may be connected to any replica of this service.
 */
@Component
public class SeatBroadcaster {
    private static final Logger log = LoggerFactory.getLogger(SeatBroadcaster.class);
    static final String CHANNEL = "seat-changes";

    public record SeatsChanged(UUID eventId, List<Long> seatIds, Seat.Status status) {}

    private final StringRedisTemplate redis;
    private final SimpMessagingTemplate sockets;
    private final JsonMapper json;

    SeatBroadcaster(StringRedisTemplate redis, SimpMessagingTemplate sockets, JsonMapper json) {
        this.redis = redis;
        this.sockets = sockets;
        this.json = json;
    }

    /** After commit only, so nobody is ever shown a change that was rolled back. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(SeatsChanged change) {
        try {
            redis.convertAndSend(CHANNEL, json.writeValueAsString(change));
        } catch (DataAccessException e) {
            log.warn("Seat update was not broadcast: {}", e.getMessage());
        }
    }

    private void deliver(String message) {
        var change = json.readValue(message, SeatsChanged.class);
        sockets.convertAndSend("/topic/events/" + change.eventId() + "/seats", change);
    }

    @Configuration
    static class Subscription {
        @Bean
        RedisMessageListenerContainer seatChanges(RedisConnectionFactory connections, SeatBroadcaster broadcaster) {
            var container = new RedisMessageListenerContainer();
            container.setConnectionFactory(connections);
            container.addMessageListener((message, pattern) -> broadcaster.deliver(new String(message.getBody())),
                    ChannelTopic.of(CHANNEL));
            return container;
        }
    }
}
