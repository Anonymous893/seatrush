package com.seatrush.payments;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

import java.util.UUID;

@Entity
public class Payment {
    public enum Status { PROCESSING, SUCCEEDED, FAILED, REFUNDED }

    @Id
    private UUID id;
    private UUID bookingId;
    private String userId;
    private long amountCents;
    private String currency;
    @Enumerated(EnumType.STRING)
    private Status status = Status.PROCESSING;
    private String provider;
    private String providerRef;
    private String checkoutUrl;
    private String failureReason;
    private String idempotencyKey;
    // Boxed so Spring Data can tell a new payment (null) from a stored one.
    @Version
    private Long version;

    protected Payment() {}

    public Payment(UUID bookingId, String userId, long amountCents, String currency, String provider,
                   String idempotencyKey) {
        this.id = UUID.randomUUID();
        this.bookingId = bookingId;
        this.userId = userId;
        this.amountCents = amountCents;
        this.currency = currency;
        this.provider = provider;
        this.idempotencyKey = idempotencyKey;
    }

    void awaitCheckout(String ref, String url) {
        this.providerRef = ref;
        this.checkoutUrl = url;
    }

    void succeed(String ref) {
        this.status = Status.SUCCEEDED;
        this.providerRef = ref;
        this.failureReason = null;
    }

    void fail(String reason) {
        this.status = Status.FAILED;
        this.failureReason = reason;
    }

    void refund() { this.status = Status.REFUNDED; }

    public UUID getId() { return id; }

    public UUID getBookingId() { return bookingId; }

    public String getUserId() { return userId; }

    public long getAmountCents() { return amountCents; }

    public String getCurrency() { return currency; }

    public Status getStatus() { return status; }

    public String getProviderRef() { return providerRef; }

    public String getCheckoutUrl() { return checkoutUrl; }

    public String getFailureReason() { return failureReason; }
}
