package com.seatrush.bookings;

import com.seatrush.common.security.CurrentUser;
import com.seatrush.common.web.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class AnalyticsService {
    public record DailySales(LocalDate date, long tickets, long revenueCents) {}

    public record EventSales(UUID eventId, String title, Instant startsAt, long capacity, long sold,
                             long revenueCents) {}

    public record SectionSales(String code, String name, long capacity, long sold, long held, long revenueCents) {}

    public record Overview(long revenueCents, long ticketsSold, long capacity, List<DailySales> daily,
                           List<EventSales> events) {}

    public record EventReport(EventSales summary, long checkedIn, List<DailySales> daily,
                              List<SectionSales> sections) {}

    private static final String DAILY = """
            select d::date as date, count(bs.id) as tickets, coalesce(sum(s.price_cents), 0) as revenue_cents
            from generate_series(current_date - 13, current_date, interval '1 day') d
            left join (booking b join event_snapshot e on e.event_id = b.event_id and %s
                       join booking_seat bs on bs.booking_id = b.id and bs.active
                       join seat s on s.id = bs.seat_id)
              on b.status = 'CONFIRMED' and b.confirmed_at::date = d::date
            group by d order by d""";

    private static final String EVENTS = """
            select e.event_id, e.title, e.starts_at, count(s.id) as capacity,
                   count(s.id) filter (where s.status = 'SOLD') as sold,
                   coalesce(sum(s.price_cents) filter (where s.status = 'SOLD'), 0) as revenue_cents
            from event_snapshot e join seat s on s.event_id = e.event_id
            where %s group by e.event_id order by e.starts_at""";

    private final JdbcClient jdbc;
    private final EventSnapshotRepository events;

    AnalyticsService(JdbcClient jdbc, EventSnapshotRepository events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    public Overview overview(CurrentUser user) {
        List<EventSales> sales = jdbc.sql(EVENTS.formatted("e.organizer_id = ?")).param(user.id())
                .query(EventSales.class).list();
        List<DailySales> daily = jdbc.sql(DAILY.formatted("e.organizer_id = ?")).param(user.id())
                .query(DailySales.class).list();
        return new Overview(sales.stream().mapToLong(EventSales::revenueCents).sum(),
                sales.stream().mapToLong(EventSales::sold).sum(),
                sales.stream().mapToLong(EventSales::capacity).sum(), daily, sales);
    }

    public EventReport event(UUID eventId, CurrentUser user) {
        events.findById(eventId).filter(e -> user.canManage(e.getOrganizerId()))
                .orElseThrow(() -> ApiException.notFound("Event"));
        var summary = jdbc.sql(EVENTS.formatted("e.event_id = ?")).param(eventId).query(EventSales.class).single();
        var daily = jdbc.sql(DAILY.formatted("e.event_id = ?")).param(eventId).query(DailySales.class).list();
        var sections = jdbc.sql("""
                select es.code, es.name, count(*) as capacity, count(*) filter (where s.status = 'SOLD') as sold,
                       count(*) filter (where s.status = 'HELD') as held,
                       coalesce(sum(s.price_cents) filter (where s.status = 'SOLD'), 0) as revenue_cents
                from event_section es join seat s on s.event_id = es.event_id and s.section_code = es.code
                where es.event_id = ? group by es.event_id, es.code order by es.position""")
                .param(eventId).query(SectionSales.class).list();
        long checkedIn = jdbc.sql("""
                select count(*) from booking_seat bs join booking b on b.id = bs.booking_id
                where b.event_id = ? and bs.checked_in_at is not null""").param(eventId).query(Long.class).single();
        return new EventReport(summary, checkedIn, daily, sections);
    }
}
