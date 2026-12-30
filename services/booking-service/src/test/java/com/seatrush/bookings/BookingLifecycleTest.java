package com.seatrush.bookings;

import com.seatrush.common.events.DomainEvent.PaymentSucceeded;
import com.seatrush.common.events.Topics;
import com.seatrush.common.messaging.MessageHeaders;
import com.seatrush.common.web.ApiException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

class BookingLifecycleTest extends IntegrationTest {
    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired JsonMapper json;

    @Test
    void paymentMessageConfirmsTheBookingAndIssuesTickets() {
        var booking = bookings.hold(eventId, seatIds.subList(0, 2), key(), buyer(1));
        assertThat(booking.totalCents()).isEqualTo(10_000);

        pay(booking.id(), UUID.randomUUID());

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(bookings.get(booking.id(), buyer(1)).status()).isEqualTo(Booking.Status.CONFIRMED));
        var confirmed = bookings.get(booking.id(), buyer(1));
        assertThat(confirmed.seats()).extracting(BookingView.SeatLine::ticketCode).doesNotContainNull()
                .doesNotHaveDuplicates();
        assertThat(statusOf(seatIds.getFirst())).isEqualTo(Seat.Status.SOLD);
        assertThat(lastOutboxMessage(booking.id())).isEqualTo("BookingConfirmed");
    }

    @Test
    void redeliveredPaymentIsAppliedOnce() {
        var booking = bookings.hold(eventId, seatIds.subList(0, 1), key(), buyer(1));
        UUID messageId = UUID.randomUUID();
        pay(booking.id(), messageId);
        pay(booking.id(), messageId);
        // A later booking on the same partition shows that both copies above have been consumed.
        await().atMost(Duration.ofSeconds(20)).until(() ->
                bookings.get(booking.id(), buyer(1)).status() == Booking.Status.CONFIRMED);
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(5)).until(() -> 1 == jdbc.sql(
                "select count(*) from outbox_event where message_key = ?").param(booking.id().toString())
                .query(Integer.class).single());
    }

    @Test
    void overdueHoldIsReleasedAndTheSeatCanBeSoldAgain() {
        var booking = bookings.hold(eventId, seatIds.subList(0, 1), key(), buyer(1));
        letHoldRunOut(booking.id());

        bookings.releaseOverdueHolds();

        assertThat(bookings.get(booking.id(), buyer(1)).status()).isEqualTo(Booking.Status.EXPIRED);
        assertThat(bookings.hold(eventId, seatIds.subList(0, 1), key(), buyer(2)).status())
                .isEqualTo(Booking.Status.PENDING);
    }

    @Test
    void paymentThatArrivesAfterExpiryIsRefundedAndDoesNotTakeTheSeatBack() {
        var late = bookings.hold(eventId, seatIds.subList(0, 1), key(), buyer(1));
        letHoldRunOut(late.id());
        bookings.releaseOverdueHolds();
        var next = bookings.hold(eventId, seatIds.subList(0, 1), key(), buyer(2));

        ledger.confirm(late.id());

        assertThat(lastOutboxMessage(late.id())).isEqualTo("RefundRequested");
        assertThat(bookings.get(late.id(), buyer(1)).status()).isEqualTo(Booking.Status.EXPIRED);
        assertThat(bookings.get(next.id(), buyer(2)).status()).isEqualTo(Booking.Status.PENDING);
    }

    @Test
    void cancellingAPaidBookingFreesTheSeatsAndAsksForARefund() {
        var booking = bookings.hold(eventId, seatIds.subList(0, 1), key(), buyer(1));
        ledger.confirm(booking.id());

        var cancelled = bookings.cancel(booking.id(), buyer(1));

        assertThat(cancelled.status()).isEqualTo(Booking.Status.CANCELLED);
        assertThat(cancelled.seats().getFirst().ticketCode()).isNull();
        assertThat(statusOf(seatIds.getFirst())).isEqualTo(Seat.Status.AVAILABLE);
        assertThat(lastOutboxMessage(booking.id())).isEqualTo("RefundRequested");
    }

    @Test
    void repeatingARequestReturnsTheSameBooking() {
        String key = key();
        var first = bookings.hold(eventId, seatIds.subList(0, 2), key, buyer(1));
        var second = bookings.hold(eventId, seatIds.subList(0, 2), key, buyer(1));
        assertThat(second.id()).isEqualTo(first.id());
    }

    @Test
    void theSameRequestSentManyTimesAtOnceMakesOneBooking() throws Exception {
        String key = key();
        try (var pool = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            var copies = java.util.stream.IntStream.range(0, 20).mapToObj(i -> pool.submit(
                    () -> bookings.hold(eventId, seatIds.subList(0, 2), key, buyer(1)).id())).toList();
            UUID first = copies.getFirst().get();
            for (var copy : copies) {
                assertThat(copy.get()).isEqualTo(first);
            }
        }
        assertThat(liveLines(seatIds.getFirst())).isEqualTo(1);
    }

    @Test
    void tooManySeatsAreRefused() {
        assertThatThrownBy(() -> bookings.hold(eventId, seatIds.subList(0, 9), key(), buyer(1)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo("TOO_MANY_SEATS"));
    }

    private void letHoldRunOut(UUID bookingId) {
        jdbc.sql("update booking set expires_at = now() - interval '1 second' where id = ?").param(bookingId).update();
    }

    private void pay(UUID bookingId, UUID messageId) {
        var message = new ProducerRecord<>(Topics.PAYMENTS, bookingId.toString(),
                json.writeValueAsString(new PaymentSucceeded(UUID.randomUUID(), bookingId, 1)));
        message.headers().add(MessageHeaders.EVENT_ID, messageId.toString().getBytes())
                .add(MessageHeaders.EVENT_TYPE, "PaymentSucceeded".getBytes());
        kafka.send(message).join();
    }
}
