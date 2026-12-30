package com.seatrush.payments;

import com.seatrush.common.events.DomainEvent.RefundRequested;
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
public class RefundListener {
    private final PaymentLedger ledger;
    private final Inbox inbox;
    private final JsonMapper json;

    RefundListener(PaymentLedger ledger, Inbox inbox, JsonMapper json) {
        this.ledger = ledger;
        this.inbox = inbox;
        this.json = json;
    }

    @KafkaListener(topics = Topics.BOOKINGS)
    @Transactional
    public void on(@Payload String payload, @Header(MessageHeaders.EVENT_TYPE) String type,
                   @Header(MessageHeaders.EVENT_ID) String id) {
        if (type.equals("RefundRequested") && inbox.firstDelivery(id)) {
            ledger.refund(json.readValue(payload, RefundRequested.class).bookingId());
        }
    }
}
