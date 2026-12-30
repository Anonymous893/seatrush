package com.seatrush.notifications;

import com.seatrush.common.events.DomainEvent.BookingConfirmed;
import com.seatrush.common.events.Topics;
import com.seatrush.common.messaging.Inbox;
import com.seatrush.common.messaging.MessageHeaders;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Component
public class BookingListener {
    private final TicketMailer mailer;
    private final Inbox inbox;
    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final MeterRegistry metrics;

    BookingListener(TicketMailer mailer, Inbox inbox, JdbcClient jdbc, JsonMapper json, MeterRegistry metrics) {
        this.mailer = mailer;
        this.inbox = inbox;
        this.jdbc = jdbc;
        this.json = json;
        this.metrics = metrics;
    }

    @KafkaListener(topics = Topics.BOOKINGS)
    @Transactional
    public void on(@Payload String payload, @Header(MessageHeaders.EVENT_TYPE) String type,
                   @Header(MessageHeaders.EVENT_ID) String id) {
        if (!type.equals("BookingConfirmed") || !inbox.firstDelivery(id)) {
            return;
        }
        var booking = json.readValue(payload, BookingConfirmed.class);
        jdbc.sql("insert into notification (booking_id, kind, recipient) values (?, 'TICKETS', ?)")
                .params(booking.bookingId(), booking.userEmail()).update();
        mailer.send(booking); // Last, so a mail failure rolls the rows back and the message is retried.
        metrics.counter("seatrush.emails").increment();
    }
}
