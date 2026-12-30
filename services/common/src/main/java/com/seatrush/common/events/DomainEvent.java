package com.seatrush.common.events;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Every message that crosses a service boundary. The simple class name is the wire type. */
public sealed interface DomainEvent {

    record EventPublished(UUID eventId, String title, String organizerId, String venueName, Instant startsAt,
                          String currency, List<Section> sections) implements DomainEvent {
        public record Section(String code, String name, int rows, int seatsPerRow, long priceCents) {}
    }

    record BookingConfirmed(UUID bookingId, String reference, UUID eventId, String eventTitle, String venueName,
                            Instant startsAt, String userId, String userEmail, String userName, long totalCents,
                            String currency, List<Ticket> tickets) implements DomainEvent {
        public record Ticket(String code, String section, String row, int seat) {}
    }

    /** Compensation step of the saga: money was taken for seats the buyer no longer holds. */
    record RefundRequested(UUID bookingId, String reason) implements DomainEvent {}

    record PaymentSucceeded(UUID paymentId, UUID bookingId, long amountCents) implements DomainEvent {}

    record PaymentFailed(UUID paymentId, UUID bookingId, String reason) implements DomainEvent {}

    record PaymentRefunded(UUID paymentId, UUID bookingId, long amountCents) implements DomainEvent {}
}
