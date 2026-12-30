package com.seatrush.payments;

/** The seam between our payment records and whoever moves the money. */
interface PaymentProvider {

    sealed interface Result {
        record Succeeded(String reference) implements Result {}

        record Declined(String reason) implements Result {}

        /** The buyer finishes on the provider's page and a webhook reports the outcome. */
        record RedirectRequired(String reference, String url) implements Result {}
    }

    String name();

    Result charge(Payment payment, String paymentMethod);

    void refund(Payment payment);
}
