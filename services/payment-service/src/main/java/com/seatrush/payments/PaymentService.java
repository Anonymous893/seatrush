package com.seatrush.payments;

import com.seatrush.common.security.CurrentUser;
import com.seatrush.common.web.ApiException;
import com.seatrush.payments.Payment.Status;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class PaymentService {
    private static final List<Status> LIVE = List.of(Status.PROCESSING, Status.SUCCEEDED);

    private final PaymentRepository payments;
    private final PaymentLedger ledger;
    private final PaymentProvider provider;
    private final BookingClient bookings;
    private final MeterRegistry metrics;

    PaymentService(PaymentRepository payments, PaymentLedger ledger, PaymentProvider provider, BookingClient bookings,
                   MeterRegistry metrics) {
        this.payments = payments;
        this.ledger = ledger;
        this.provider = provider;
        this.bookings = bookings;
        this.metrics = metrics;
    }

    public Payment pay(UUID bookingId, String paymentMethod, String idempotencyKey, CurrentUser user, String token) {
        var replay = payments.findByUserIdAndIdempotencyKey(user.id(), idempotencyKey);
        if (replay.isPresent()) {
            if (!replay.get().getBookingId().equals(bookingId)) {
                throw ApiException.conflict("IDEMPOTENCY_KEY_REUSED", "This key was used for another booking");
            }
            return replay.get();
        }
        // booking-service answers only for the buyer's own booking, so this also proves ownership.
        var booking = bookings.get(bookingId, token);
        var live = payments.findFirstByBookingIdAndStatusIn(bookingId, LIVE);
        if (live.isPresent()) {
            return live.get();
        }
        if (!"PENDING".equals(booking.status()) || booking.expiresAt().isBefore(Instant.now())) {
            throw ApiException.conflict("BOOKING_NOT_PAYABLE", "Your hold on these seats has ended");
        }
        Payment payment;
        try {
            payment = ledger.open(new Payment(bookingId, user.id(), booking.totalCents(), booking.currency(),
                    provider.name(), idempotencyKey));
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("PAYMENT_IN_PROGRESS", "A payment for this booking is already in progress");
        }
        payment = ledger.settle(payment.getId(), provider.charge(payment, paymentMethod));
        metrics.counter("seatrush.payments", "status", payment.getStatus().name()).increment();
        return payment;
    }
}
