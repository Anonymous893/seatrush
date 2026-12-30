package com.seatrush.bookings;

import com.seatrush.bookings.SeatBroadcaster.SeatsChanged;
import com.seatrush.common.events.DomainEvent.BookingConfirmed;
import com.seatrush.common.events.DomainEvent.RefundRequested;
import com.seatrush.common.events.Topics;
import com.seatrush.common.messaging.Outbox;
import com.seatrush.common.security.CurrentUser;
import com.seatrush.common.web.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Every state change of a booking, one transaction each. */
@Component
@Transactional
public class BookingLedger {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String REFERENCE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final BookingRepository bookings;
    private final SeatRepository seats;
    private final EventSnapshotRepository events;
    private final EventSectionNames sectionNames;
    private final Outbox outbox;
    private final ApplicationEventPublisher changes;
    private final HoldSettings settings;

    BookingLedger(BookingRepository bookings, SeatRepository seats, EventSnapshotRepository events,
                  EventSectionNames sectionNames, Outbox outbox, ApplicationEventPublisher changes,
                  HoldSettings settings) {
        this.bookings = bookings;
        this.seats = seats;
        this.events = events;
        this.sectionNames = sectionNames;
        this.outbox = outbox;
        this.changes = changes;
        this.settings = settings;
    }

    public BookingView hold(UUID bookingId, UUID eventId, List<Long> seatIds, String key, CurrentUser buyer) {
        EventSnapshot event = events.findById(eventId).orElseThrow(() -> ApiException.notFound("Event"));
        Instant now = Instant.now();
        if (event.getStartsAt().isBefore(now)) {
            throw ApiException.conflict("EVENT_STARTED", "Sales for this event have ended");
        }
        List<Seat> wanted = seats.findByEventIdAndIdInOrderById(eventId, seatIds);
        if (wanted.size() != seatIds.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UNKNOWN_SEAT", "Some seats do not belong to this event");
        }
        List<Long> taken = wanted.stream().filter(s -> s.getStatus() != Seat.Status.AVAILABLE).map(Seat::getId).toList();
        if (!taken.isEmpty()) {
            throw seatsTaken(taken);
        }
        var booking = bookings.saveAndFlush(new Booking(bookingId, reference(), event, buyer, key, wanted, now,
                settings.duration()));
        changes.publishEvent(new SeatsChanged(eventId, seatIds, Seat.Status.HELD));
        return BookingView.of(booking);
    }

    /**
     * Applies a successful payment. If the hold ended before the money arrived, the seats may already belong to
     * someone else, so the booking stays closed and the buyer is refunded.
     */
    public Optional<Booking.Status> confirm(UUID bookingId) {
        var found = bookings.lock(bookingId);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Booking booking = found.get();
        switch (booking.getStatus()) {
            case PENDING -> {
                booking.confirm(Instant.now(), BookingLedger::ticketCode);
                var event = booking.getEvent();
                Map<String, String> names = sectionNames.of(event.getEventId());
                outbox.publish(Topics.BOOKINGS, bookingId, new BookingConfirmed(bookingId, booking.getReference(),
                        event.getEventId(), event.getTitle(), event.getVenueName(), event.getStartsAt(),
                        booking.getUserId(), booking.getUserEmail(), booking.getUserName(), booking.getTotalCents(),
                        event.getCurrency(), booking.getSeats().stream().map(line -> new BookingConfirmed.Ticket(
                                line.getTicketCode(), names.get(line.getSeat().getSectionCode()),
                                line.getSeat().getRowLabel(), line.getSeat().getSeatNumber())).toList()));
                changes.publishEvent(new SeatsChanged(event.getEventId(), booking.seatIds(), Seat.Status.SOLD));
            }
            case EXPIRED, CANCELLED -> outbox.publish(Topics.BOOKINGS, bookingId,
                    new RefundRequested(bookingId, "The hold ended before the payment completed"));
            case CONFIRMED -> { /* Already applied. */ }
        }
        return Optional.of(booking.getStatus());
    }

    public Booking cancel(UUID bookingId, CurrentUser user) {
        Booking booking = bookings.lock(bookingId).filter(b -> user.canManage(b.getUserId()))
                .orElseThrow(() -> ApiException.notFound("Booking"));
        switch (booking.getStatus()) {
            case PENDING -> end(booking, Booking.Status.CANCELLED);
            case CONFIRMED -> {
                if (booking.getEvent().getStartsAt().isBefore(Instant.now())) {
                    throw ApiException.conflict("EVENT_STARTED", "This event has already started");
                }
                if (booking.getSeats().stream().anyMatch(s -> s.getCheckedInAt() != null)) {
                    throw ApiException.conflict("TICKET_USED", "A ticket from this booking has already been used");
                }
                end(booking, Booking.Status.CANCELLED);
                outbox.publish(Topics.BOOKINGS, bookingId, new RefundRequested(bookingId, "Cancelled by the buyer"));
            }
            case EXPIRED, CANCELLED -> { /* Nothing left to cancel. */ }
        }
        return booking;
    }

    /** Returns the booking if this call expired it, or empty if it was paid or cancelled in the meantime. */
    public Optional<Booking> expire(UUID bookingId) {
        return bookings.lock(bookingId)
                .filter(b -> b.getStatus() == Booking.Status.PENDING && b.getExpiresAt().isBefore(Instant.now()))
                .map(b -> end(b, Booking.Status.EXPIRED));
    }

    private Booking end(Booking booking, Booking.Status outcome) {
        booking.end(outcome);
        changes.publishEvent(new SeatsChanged(booking.getEvent().getEventId(), booking.seatIds(),
                Seat.Status.AVAILABLE));
        return booking;
    }

    static ApiException seatsTaken(List<Long> seatIds) {
        return new ApiException(HttpStatus.CONFLICT, "SEATS_TAKEN", "Someone else just took one of those seats",
                Map.of("seatIds", seatIds));
    }

    private static String reference() {
        return RANDOM.ints(8, 0, REFERENCE_ALPHABET.length())
                .collect(StringBuilder::new, (sb, i) -> sb.append(REFERENCE_ALPHABET.charAt(i)), StringBuilder::append)
                .toString();
    }

    /** 128 random bits: possession of the code is what admits someone, so it must not be guessable. */
    private static String ticketCode() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
