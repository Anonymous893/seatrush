package com.seatrush.bookings;

import com.seatrush.bookings.InventoryListener.InventoryCreated;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Gives each demo event two weeks of invented sales, so seat maps and dashboards are not empty. */
@Component
@Profile("demo")
class DemoSales {
    private static final String[] NAMES = {"Maya", "Leo", "Priya", "Jonah", "Sofia", "Kai", "Amara", "Noah"};

    private final JdbcClient jdbc;

    DemoSales(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Runs inside the transaction that created the seats. */
    @EventListener
    void sell(InventoryCreated created) {
        var random = ThreadLocalRandom.current();
        double fill = random.nextDouble(0.15, 0.75);
        List<Long> seats = jdbc.sql("select id from seat where event_id = ? order by id")
                .param(created.eventId()).query(Long.class).list();
        for (int i = 0; i < seats.size(); ) {
            int party = Math.min(1 + random.nextInt(5), seats.size() - i);
            if (random.nextDouble() < fill) {
                sell(created.eventId(), seats.subList(i, i + party), random);
            }
            i += party;
        }
    }

    private void sell(UUID eventId, List<Long> seatIds, ThreadLocalRandom random) {
        UUID id = UUID.randomUUID();
        // The exponent skews sales toward recent days, like a real on-sale building up to the event.
        double daysAgo = 14 * Math.pow(random.nextDouble(), 1.3);
        String name = NAMES[random.nextInt(NAMES.length)];
        jdbc.sql("""
                        insert into booking (id, reference, event_id, user_id, user_email, user_name, status, total_cents,
                                             idempotency_key, created_at, expires_at, confirmed_at)
                        select :id, :ref, :event, 'demo-' || lower(:name), lower(:name) || '@example.test', :name,
                               'CONFIRMED', sum(price_cents), :ref, at, at + interval '8 minutes', at
                        from seat, (select now() - make_interval(secs => :secs) as at) t
                        where seat.id in (:seats) group by at""")
                .param("id", id).param("ref", id.toString().substring(0, 13).toUpperCase()).param("event", eventId)
                .param("name", name).param("secs", daysAgo * 86_400).param("seats", seatIds).update();
        jdbc.sql("""
                insert into booking_seat (booking_id, seat_id, ticket_code)
                select :id, id, replace(gen_random_uuid()::text, '-', '') from seat where id in (:seats)""")
                .param("id", id).param("seats", seatIds).update();
        jdbc.sql("update seat set status = 'SOLD', version = version + 1 where id in (:seats)")
                .param("seats", seatIds).update();
    }
}
