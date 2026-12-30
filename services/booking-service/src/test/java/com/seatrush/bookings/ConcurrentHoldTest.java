package com.seatrush.bookings;

import com.seatrush.common.web.ApiException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** The promise of the whole system: however many people click at once, a seat is sold once. */
class ConcurrentHoldTest extends IntegrationTest {
    static final int BUYERS = 200;

    @Test
    void oneSeatGoesToExactlyOneOfManyBuyers() throws Exception {
        Long seat = seatIds.getFirst();
        int winners = rush(i -> List.of(seat));

        assertThat(winners).isEqualTo(1);
        assertThat(liveLines(seat)).isEqualTo(1);
        assertThat(statusOf(seat)).isEqualTo(Seat.Status.HELD);
    }

    @Test
    void overlappingGroupsNeverShareASeatOrGetHalfAGroup() throws Exception {
        // Buyer i wants seats i, i+1 and i+2, so every request collides with its neighbours.
        int winners = rush(i -> List.of(seatIds.get(i % 18), seatIds.get(i % 18 + 1), seatIds.get(i % 18 + 2)));

        long held = seatIds.stream().filter(s -> statusOf(s) == Seat.Status.HELD).count();
        assertThat(winners).isPositive();
        assertThat(held).isEqualTo(winners * 3L);
        assertThat(seatIds).allSatisfy(s -> assertThat(liveLines(s)).isLessThanOrEqualTo(1));
    }

    interface Choice {
        List<Long> seatsFor(int buyer);
    }

    int rush(Choice choice) throws Exception {
        var winners = new AtomicInteger();
        var start = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var attempts = java.util.stream.IntStream.range(0, BUYERS).mapToObj(i -> pool.submit(() -> {
                start.await();
                try {
                    bookings.hold(eventId, choice.seatsFor(i), key(), buyer(i));
                    winners.incrementAndGet();
                } catch (ApiException e) {
                    assertThat(e.code()).isEqualTo("SEATS_TAKEN");
                }
                return null;
            })).toList();
            start.countDown();
            for (var attempt : attempts) {
                attempt.get();
            }
        }
        return winners.get();
    }
}
