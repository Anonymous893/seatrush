package com.seatrush.payments;

import com.seatrush.payments.PaymentProvider.Result;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.net.Webhook;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

@RestController
class StripeWebhookController {
    private final PaymentLedger ledger;
    private final JsonMapper json;
    private final String secret;

    StripeWebhookController(PaymentLedger ledger, JsonMapper json, PaymentConfig.Settings settings) {
        this.ledger = ledger;
        this.json = json;
        this.secret = settings.stripeWebhookSecret();
    }

    /** The signature covers the raw bytes, so the body must stay a string until it is verified. */
    @PostMapping("/api/payments/webhooks/stripe")
    ResponseEntity<Void> receive(@RequestBody String payload, @RequestHeader("Stripe-Signature") String signature) {
        if (!StringUtils.hasText(secret)) {
            return ResponseEntity.notFound().build();
        }
        try {
            Webhook.Signature.verifyHeader(payload, signature, secret, Webhook.DEFAULT_TOLERANCE);
        } catch (SignatureVerificationException e) {
            return ResponseEntity.badRequest().build();
        }
        JsonNode event = json.readTree(payload);
        JsonNode session = event.path("data").path("object");
        switch (event.path("type").asString("")) {
            case "checkout.session.completed" -> ledger.settle(paymentId(session),
                    new Result.Succeeded(session.path("id").asString()));
            case "checkout.session.expired" -> ledger.settle(paymentId(session),
                    new Result.Declined("Checkout was not completed in time."));
            default -> { /* Not an event we subscribe to. */ }
        }
        return ResponseEntity.ok().build();
    }

    private static UUID paymentId(JsonNode session) {
        return UUID.fromString(session.path("client_reference_id").asString());
    }
}
