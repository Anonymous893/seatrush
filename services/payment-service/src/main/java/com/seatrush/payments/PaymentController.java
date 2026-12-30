package com.seatrush.payments;

import com.seatrush.common.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/payments")
class PaymentController {
    record PayRequest(@NotNull UUID bookingId, @NotBlank String paymentMethod) {}

    record PaymentView(UUID id, UUID bookingId, Payment.Status status, long amountCents, String currency,
                       String redirectUrl, String failureReason) {
        static PaymentView of(Payment p) {
            return new PaymentView(p.getId(), p.getBookingId(), p.getStatus(), p.getAmountCents(), p.getCurrency(),
                    p.getStatus() == Payment.Status.PROCESSING ? p.getCheckoutUrl() : null, p.getFailureReason());
        }
    }

    private final PaymentService payments;
    private final PaymentProvider provider;

    PaymentController(PaymentService payments, PaymentProvider provider) {
        this.payments = payments;
        this.provider = provider;
    }

    @GetMapping("/config")
    Map<String, String> config() {
        return Map.of("provider", provider.name());
    }

    @PostMapping
    PaymentView pay(@Valid @RequestBody PayRequest request,
                    @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String key,
                    @AuthenticationPrincipal Jwt jwt) {
        return PaymentView.of(payments.pay(request.bookingId(), request.paymentMethod(), key, CurrentUser.from(jwt),
                jwt.getTokenValue()));
    }
}
