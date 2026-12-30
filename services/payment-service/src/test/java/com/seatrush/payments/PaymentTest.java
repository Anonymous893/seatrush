package com.seatrush.payments;

import com.seatrush.common.security.CurrentUser;
import com.seatrush.common.web.ApiException;
import com.stripe.net.Webhook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "seatrush.payments.stripe-webhook-secret=" + PaymentTest.SECRET)
@AutoConfigureMockMvc
@Testcontainers
class PaymentTest {
    static final String SECRET = "whsec_test";
    private static final CurrentUser BUYER = new CurrentUser("u1", "u1@example.test", "U One", false);

    @Container @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");
    @Container @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.1");

    @MockitoBean BookingClient bookings;
    @Autowired PaymentService service;
    @Autowired PaymentLedger ledger;
    @Autowired PaymentRepository payments;
    @Autowired JdbcClient jdbc;
    @Autowired MockMvc mvc;

    UUID booking;

    @BeforeEach
    void heldBooking() {
        booking = UUID.randomUUID();
        when(bookings.get(eq(booking), any())).thenReturn(
                new BookingClient.Booking(booking, "PENDING", Instant.now().plusSeconds(300), 12_500, "USD"));
    }

    @Test
    void chargesTheAmountBookingServiceReports() {
        var payment = pay("pm_card_visa", "k1");
        assertThat(payment.getStatus()).isEqualTo(Payment.Status.SUCCEEDED);
        assertThat(payment.getAmountCents()).isEqualTo(12_500);
        assertThat(messages("PaymentSucceeded")).isEqualTo(1);
    }

    @Test
    void aDeclinedCardCanBeReplacedWithAnother() {
        assertThat(pay("pm_card_chargeDeclined", "k1").getStatus()).isEqualTo(Payment.Status.FAILED);
        assertThat(pay("pm_card_visa", "k2").getStatus()).isEqualTo(Payment.Status.SUCCEEDED);
    }

    @Test
    void impatientClickingChargesOnce() throws Exception {
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var clicks = IntStream.range(0, 30).mapToObj(i -> pool.submit(() -> {
                try {
                    pay("pm_card_visa", "click-" + i);
                } catch (ApiException e) {
                    assertThat(e.code()).isEqualTo("PAYMENT_IN_PROGRESS");
                }
            })).toList();
            for (var click : clicks) {
                click.get();
            }
        }
        assertThat(messages("PaymentSucceeded")).isEqualTo(1);
    }

    @Test
    void anEndedHoldCannotBePaidFor() {
        when(bookings.get(eq(booking), any())).thenReturn(
                new BookingClient.Booking(booking, "EXPIRED", Instant.now().minusSeconds(5), 12_500, "USD"));
        assertThatThrownBy(() -> pay("pm_card_visa", "k1"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("BOOKING_NOT_PAYABLE"));
    }

    @Test
    void refundHappensOnce() {
        pay("pm_card_visa", "k1");
        ledger.refund(booking);
        ledger.refund(booking);
        assertThat(messages("PaymentRefunded")).isEqualTo(1);
    }

    @Test
    void stripeWebhookSettlesThePaymentOnlyWithAValidSignature() throws Exception {
        var open = ledger.open(new Payment(booking, BUYER.id(), 12_500, "USD", "stripe", "k-" + booking));
        String body = """
                {"type":"checkout.session.completed","data":{"object":{"id":"cs_%s","client_reference_id":"%s"}}}"""
                .formatted(booking, open.getId());
        long now = Webhook.Util.getTimeNow();
        String signature = "t=" + now + ",v1=" + Webhook.Util.computeHmacSha256(SECRET, now + "." + body);

        mvc.perform(post("/api/payments/webhooks/stripe").content(body).header("Stripe-Signature", "t=1,v1=forged"))
                .andExpect(status().isBadRequest());
        assertThat(payments.findById(open.getId()).orElseThrow().getStatus()).isEqualTo(Payment.Status.PROCESSING);

        for (int delivery = 0; delivery < 2; delivery++) {
            mvc.perform(post("/api/payments/webhooks/stripe").content(body).header("Stripe-Signature", signature))
                    .andExpect(status().isOk());
        }
        assertThat(payments.findById(open.getId()).orElseThrow().getStatus()).isEqualTo(Payment.Status.SUCCEEDED);
        assertThat(messages("PaymentSucceeded")).isEqualTo(1);
    }

    private Payment pay(String card, String key) {
        return service.pay(booking, card, booking + key, BUYER, "token");
    }

    private int messages(String type) {
        return jdbc.sql("select count(*) from outbox_event where message_key = ? and event_type = ?")
                .params(booking.toString(), type).query(Integer.class).single();
    }
}
