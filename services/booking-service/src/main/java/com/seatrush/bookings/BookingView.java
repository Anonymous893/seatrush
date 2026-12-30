package com.seatrush.bookings;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record BookingView(UUID id, String reference, UUID eventId, String eventTitle, String venueName,
                          Instant startsAt, Booking.Status status, Instant createdAt, Instant expiresAt,
                          long totalCents, String currency, List<SeatLine> seats) {

    public record SeatLine(Long seatId, String section, String row, int number, long priceCents, String ticketCode,
                           Instant checkedInAt) {}

    static BookingView of(Booking b) {
        var event = b.getEvent();
        return new BookingView(b.getId(), b.getReference(), event.getEventId(), event.getTitle(), event.getVenueName(),
                event.getStartsAt(), b.getStatus(), b.getCreatedAt(), b.getExpiresAt(), b.getTotalCents(),
                event.getCurrency(),
                b.getSeats().stream().map(line -> {
                    Seat seat = line.getSeat();
                    return new SeatLine(seat.getId(), seat.getSectionCode(), seat.getRowLabel(), seat.getSeatNumber(),
                            seat.getPriceCents(), line.isActive() ? line.getTicketCode() : null, line.getCheckedInAt());
                }).toList());
    }
}
