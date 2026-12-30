package com.seatrush.bookings;

import com.seatrush.common.events.DomainEvent.EventPublished;
import com.seatrush.common.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/** Runs against real Postgres, Redis and Kafka. The containers start once and are shared by all test classes. */
@SpringBootTest
@AutoConfigureMockMvc
abstract class IntegrationTest {
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");
    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);
    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.1");

    static {
        POSTGRES.start();
        REDIS.start();
        KAFKA.start();
    }

    static final String ORGANIZER = "organizer-1";

    @Autowired InventoryListener inventory;
    @Autowired BookingService bookings;
    @Autowired BookingLedger ledger;
    @Autowired SeatRepository seats;
    @Autowired JdbcClient jdbc;

    UUID eventId;
    List<Long> seatIds;

    @BeforeEach
    void putAnEventOnSale() {
        eventId = UUID.randomUUID();
        inventory.create(new EventPublished(eventId, "Test Show", ORGANIZER, "Test Hall",
                Instant.now().plus(30, ChronoUnit.DAYS), "USD",
                List.of(new EventPublished.Section("A", "Floor", 2, 10, 5000))));
        seatIds = seats.map(eventId).stream().map(SeatRepository.SeatView::id).toList();
    }

    static CurrentUser buyer(Object id) {
        return new CurrentUser("buyer-" + id, "buyer" + id + "@example.test", "Buyer " + id, false);
    }

    static String key() {
        return UUID.randomUUID().toString();
    }

    Seat.Status statusOf(Long seatId) {
        return seats.findById(seatId).orElseThrow().getStatus();
    }

    long liveLines(Long seatId) {
        return jdbc.sql("select count(*) from booking_seat where seat_id = ? and active").param(seatId)
                .query(Long.class).single();
    }

    String lastOutboxMessage(UUID bookingId) {
        return jdbc.sql("select event_type from outbox_event where message_key = ? order by id desc limit 1")
                .param(bookingId.toString()).query(String.class).single();
    }
}
