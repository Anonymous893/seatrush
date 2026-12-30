package com.seatrush.payments;

import com.seatrush.common.web.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.UUID;

/** Asks booking-service what is owed. The price always comes from there and never from the browser. */
@Component
public class BookingClient {
    public record Booking(UUID id, String status, Instant expiresAt, long totalCents, String currency) {}

    private final RestClient http;

    BookingClient(RestClient.Builder builder, @Value("${seatrush.booking-service-url}") String url) {
        this.http = builder.baseUrl(url).build();
    }

    /** Forwards the buyer's token, so booking-service applies its own ownership check. */
    @Retryable(includes = {ResourceAccessException.class, HttpServerErrorException.class}, maxRetries = 2, delay = 100,
            multiplier = 2, jitter = 50)
    @ConcurrencyLimit(50)
    public Booking get(UUID bookingId, String token) {
        try {
            return http.get().uri("/api/bookings/{id}", bookingId).headers(h -> h.setBearerAuth(token))
                    .retrieve().body(Booking.class);
        } catch (HttpClientErrorException e) {
            throw new ApiException(HttpStatus.valueOf(e.getStatusCode().value()), "BOOKING_UNAVAILABLE",
                    "This booking cannot be paid for");
        }
    }
}
