package com.seatrush.bookings;

import com.seatrush.common.events.DomainEvent.PaymentSucceeded;
import com.seatrush.common.events.Topics;
import com.seatrush.common.messaging.Inbox;
import com.seatrush.common.messaging.MessageHeaders;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Component
public class PaymentListener {
    private final BookingLedger ledger;
    private final Inbox inbox;
    private final JsonMapper json;

    PaymentListener(BookingLedger ledger, Inbox inbox, JsonMapper json) {
        this.ledger = ledger;
        this.inbox = inbox;
        this.json = json;
    }

    /** A declined payment needs no action: the hold keeps running and the buyer can try another card. */
    @KafkaListener(topics = Topics.PAYMENTS)
    @Transactional
    public void on(@Payload String payload, @Header(MessageHeaders.EVENT_TYPE) String type,
                   @Header(MessageHeaders.EVENT_ID) String id) {
        if (type.equals("PaymentSucceeded") && inbox.firstDelivery(id)) {
            ledger.confirm(json.readValue(payload, PaymentSucceeded.class).bookingId());
        }
    }
}
