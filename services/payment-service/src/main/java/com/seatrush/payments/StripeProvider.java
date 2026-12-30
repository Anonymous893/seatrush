package com.seatrush.payments;

import com.stripe.StripeClient;
import com.stripe.exception.StripeException;
import com.stripe.net.RequestOptions;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.checkout.SessionCreateParams;

/** Stripe Checkout. Card details never touch this service. */
class StripeProvider implements PaymentProvider {
    private final StripeClient stripe;
    private final String returnUrl;

    StripeProvider(String secretKey, String returnUrl) {
        this.stripe = new StripeClient(secretKey);
        this.returnUrl = returnUrl;
    }

    @Override
    public String name() { return "stripe"; }

    @Override
    public Result charge(Payment payment, String paymentMethod) {
        String booking = returnUrl + "/bookings/" + payment.getBookingId();
        var params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setClientReferenceId(payment.getId().toString())
                .setSuccessUrl(booking)
                .setCancelUrl(booking)
                .addLineItem(SessionCreateParams.LineItem.builder().setQuantity(1L)
                        .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                                .setCurrency(payment.getCurrency().toLowerCase())
                                .setUnitAmount(payment.getAmountCents())
                                .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                        .setName("SeatRush tickets").build())
                                .build())
                        .build())
                .build();
        try {
            var session = stripe.v1().checkout().sessions().create(params, idempotent("charge", payment));
            return new Result.RedirectRequired(session.getId(), session.getUrl());
        } catch (StripeException e) {
            return new Result.Declined("The payment provider is unavailable. Try again in a moment.");
        }
    }

    @Override
    public void refund(Payment payment) {
        try {
            var session = stripe.v1().checkout().sessions().retrieve(payment.getProviderRef());
            stripe.v1().refunds().create(
                    RefundCreateParams.builder().setPaymentIntent(session.getPaymentIntent()).build(),
                    idempotent("refund", payment));
        } catch (StripeException e) {
            throw new IllegalStateException("Stripe refund failed for payment " + payment.getId(), e);
        }
    }

    private static RequestOptions idempotent(String action, Payment payment) {
        return RequestOptions.builder().setIdempotencyKey(action + "-" + payment.getId()).build();
    }
}
