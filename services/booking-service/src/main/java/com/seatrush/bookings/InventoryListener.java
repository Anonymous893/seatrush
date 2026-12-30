package com.seatrush.bookings;

import com.seatrush.common.events.DomainEvent.EventPublished;
import com.seatrush.common.events.Topics;
import com.seatrush.common.messaging.Inbox;
import com.seatrush.common.messaging.MessageHeaders;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.ZoneOffset;
import java.util.UUID;

/** Creates the seats of an event when it goes on sale. */
@Component
public class InventoryListener {
    record InventoryCreated(UUID eventId) {}

    private final JdbcClient jdbc;
    private final Inbox inbox;
    private final JsonMapper json;
    private final ApplicationEventPublisher publisher;

    InventoryListener(JdbcClient jdbc, Inbox inbox, JsonMapper json, ApplicationEventPublisher publisher) {
        this.jdbc = jdbc;
        this.inbox = inbox;
        this.json = json;
        this.publisher = publisher;
    }

    @KafkaListener(topics = Topics.EVENTS)
    @Transactional
    public void on(@Payload String payload, @Header(MessageHeaders.EVENT_TYPE) String type,
                   @Header(MessageHeaders.EVENT_ID) String id) {
        if (type.equals("EventPublished") && inbox.firstDelivery(id)) {
            create(json.readValue(payload, EventPublished.class));
        }
    }

    @Transactional
    public void create(EventPublished event) {
        jdbc.sql("insert into event_snapshot values (?, ?, ?, ?, ?, ?)")
                .params(event.eventId(), event.title(), event.organizerId(), event.venueName(),
                        event.startsAt().atOffset(ZoneOffset.UTC), event.currency()).update();
        int position = 0;
        for (var section : event.sections()) {
            jdbc.sql("insert into event_section values (?, ?, ?, ?)")
                    .params(event.eventId(), section.code(), section.name(), position++).update();
            jdbc.sql("""
                            insert into seat (event_id, section_code, row_label, seat_number, price_cents)
                            select :event, :section, chr(64 + r), s, :price
                            from generate_series(1, :rows) r, generate_series(1, :seats) s order by r, s""")
                    .param("event", event.eventId()).param("section", section.code())
                    .param("price", section.priceCents()).param("rows", section.rows())
                    .param("seats", section.seatsPerRow()).update();
        }
        publisher.publishEvent(new InventoryCreated(event.eventId()));
    }
}
