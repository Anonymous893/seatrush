package com.seatrush.payments;

import java.util.Map;

/** Free, offline stand-in for Stripe that uses the same names for its test cards. */
class SimulatedProvider implements PaymentProvider {
    private static final Map<String, String> DECLINES = Map.of(
            "pm_card_chargeDeclined", "Your card was declined.",
            "pm_card_chargeDeclinedInsufficientFunds", "Your card has insufficient funds.");

    @Override
    public String name() { return "simulated"; }

    @Override
    public Result charge(Payment payment, String paymentMethod) {
        String decline = DECLINES.get(paymentMethod);
        return decline != null ? new Result.Declined(decline) : new Result.Succeeded("sim_" + payment.getId());
    }

    @Override
    public void refund(Payment payment) {
        // No money moved, so there is nothing to give back.
    }
}
