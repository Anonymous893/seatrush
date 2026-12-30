package com.seatrush.bookings;

import com.seatrush.common.security.CurrentUser;
import com.seatrush.common.web.ApiException;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class BookingService {
    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    private final BookingRepository bookings;
    private final BookingLedger ledger;
    private final SeatLocks locks;
    private final HoldSettings settings;
    private final MeterRegistry metrics;

    BookingService(BookingRepository bookings, BookingLedger ledger, SeatLocks locks, HoldSettings settings,
                   MeterRegistry metrics) {
        this.bookings = bookings;
        this.ledger = ledger;
        this.locks = locks;
        this.settings = settings;
        this.metrics = metrics;
    }

    /**
     * Holds seats for a limited time. Three guards sit in front of a double booking, cheapest first:
     * a Redis lock per seat, the version column on the seat row, and a unique index on live booking lines.
     */
    public BookingView hold(UUID eventId, List<Long> requested, String key, CurrentUser buyer) {
        List<Long> seatIds = requested.stream().distinct().sorted().toList();
        if (seatIds.size() > settings.maxSeats()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TOO_MANY_SEATS",
                    "You can book up to " + settings.maxSeats() + " seats at a time");
        }
        // The id follows from the idempotency key, so a retried request owns the locks its first attempt took.
        UUID bookingId = UUID.nameUUIDFromBytes((buyer.id() + '\n' + key).getBytes(StandardCharsets.UTF_8));
        List<Long> taken = locks.acquire(eventId, seatIds, bookingId);
        if (!taken.isEmpty()) {
            count("lock_rejected");
            throw BookingLedger.seatsTaken(taken);
        }
        // From here on Postgres is involved. In a rush only a handful of requests get this far.
        var replay = bookings.findById(bookingId);
        if (replay.isPresent()) {
            return replay(eventId, seatIds, bookingId, buyer);
        }
        try {
            BookingView booking = ledger.hold(bookingId, eventId, seatIds, key, buyer);
            count("held");
            return booking;
        } catch (RuntimeException e) {
            if (bookings.existsById(bookingId)) { // The same request arrived twice at once and the other one won.
                return replay(eventId, seatIds, bookingId, buyer);
            }
            locks.release(eventId, seatIds, bookingId);
            boolean lostRace = e instanceof OptimisticLockingFailureException
                    || e instanceof PessimisticLockingFailureException || e instanceof DataIntegrityViolationException;
            count(lostRace ? "database_rejected" : "rejected");
            throw lostRace ? BookingLedger.seatsTaken(seatIds) : e;
        }
    }

    private BookingView replay(UUID eventId, List<Long> seatIds, UUID bookingId, CurrentUser buyer) {
        BookingView booking = get(bookingId, buyer);
        if (booking.status() != Booking.Status.PENDING) {
            locks.release(eventId, seatIds, bookingId);
        }
        return booking;
    }

    @Transactional(readOnly = true)
    public BookingView get(UUID id, CurrentUser user) {
        return bookings.load(id).filter(b -> user.canManage(b.getUserId())).map(BookingView::of)
                .orElseThrow(() -> ApiException.notFound("Booking"));
    }

    @Transactional(readOnly = true)
    public List<BookingView> ownedBy(CurrentUser user) {
        return bookings.ownedBy(user.id()).stream().map(BookingView::of).toList();
    }

    public BookingView cancel(UUID id, CurrentUser user) {
        ledger.cancel(id, user);
        BookingView booking = get(id, user);
        unlock(booking);
        return booking;
    }

    /** Safe on every replica at once: each expiry re-checks the booking under a row lock. */
    @Scheduled(fixedDelayString = "${seatrush.holds.sweep-interval:2s}")
    public void releaseOverdueHolds() {
        for (UUID id : bookings.overdue(Instant.now())) {
            try {
                ledger.expire(id).ifPresent(b -> {
                    bookings.load(id).map(BookingView::of).ifPresent(this::unlock);
                    count("expired");
                });
            } catch (RuntimeException e) {
                log.warn("Could not expire booking {}, will retry", id, e);
            }
        }
    }

    private void unlock(BookingView booking) {
        locks.release(booking.eventId(), booking.seats().stream().map(BookingView.SeatLine::seatId).toList(),
                booking.id());
    }

    private void count(String outcome) {
        metrics.counter("seatrush.holds", "outcome", outcome).increment();
    }
}
