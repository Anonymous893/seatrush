package com.seatrush.payments;

import com.seatrush.common.events.DomainEvent.PaymentFailed;
import com.seatrush.common.events.DomainEvent.PaymentRefunded;
import com.seatrush.common.events.DomainEvent.PaymentSucceeded;
import com.seatrush.common.events.Topics;
import com.seatrush.common.messaging.Outbox;
import com.seatrush.payments.PaymentProvider.Result;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * The transactional steps of a payment. They are separate from {@link PaymentService} so that no database
 * transaction stays open while we wait on the provider.
 */
@Component
@Transactional
public class PaymentLedger {
    private final PaymentRepository payments;
    private final Outbox outbox;
    private final PaymentProvider provider;

    PaymentLedger(PaymentRepository payments, Outbox outbox, PaymentProvider provider) {
        this.payments = payments;
        this.outbox = outbox;
        this.provider = provider;
    }

    /** Fails on a unique index if another attempt for this booking is already live. */
    public Payment open(Payment payment) {
        return payments.saveAndFlush(payment);
    }

    /** Applies a provider result once. Repeated webhooks find the payment settled and change nothing. */
    public Payment settle(UUID paymentId, Result result) {
        Payment payment = payments.lock(paymentId).orElseThrow();
        if (payment.getStatus() != Payment.Status.PROCESSING) {
            return payment;
        }
        switch (result) {
            case Result.Succeeded ok -> {
                payment.succeed(ok.reference());
                outbox.publish(Topics.PAYMENTS, payment.getBookingId(),
                        new PaymentSucceeded(payment.getId(), payment.getBookingId(), payment.getAmountCents()));
            }
            case Result.Declined declined -> {
                payment.fail(declined.reason());
                outbox.publish(Topics.PAYMENTS, payment.getBookingId(),
                        new PaymentFailed(payment.getId(), payment.getBookingId(), declined.reason()));
            }
            case Result.RedirectRequired redirect -> payment.awaitCheckout(redirect.reference(), redirect.url());
        }
        return payment;
    }

    /** The provider call is idempotent, so a crash between it and the commit is safe to retry. */
    public void refund(UUID bookingId) {
        payments.findFirstByBookingIdAndStatusIn(bookingId, List.of(Payment.Status.SUCCEEDED))
                .flatMap(p -> payments.lock(p.getId()))
                .filter(p -> p.getStatus() == Payment.Status.SUCCEEDED)
                .ifPresent(payment -> {
                    provider.refund(payment);
                    payment.refund();
                    outbox.publish(Topics.PAYMENTS, bookingId,
                            new PaymentRefunded(payment.getId(), bookingId, payment.getAmountCents()));
                });
    }
}
