package com.seatrush.bookings;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface EventSnapshotRepository extends JpaRepository<EventSnapshot, UUID> {}

interface SeatRepository extends JpaRepository<Seat, Long> {
    List<Seat> findByEventIdAndIdInOrderById(UUID eventId, Collection<Long> ids);

    record SeatView(Long id, String section, String row, int number, long priceCents, Seat.Status status) {}

    @Query("""
            select new com.seatrush.bookings.SeatRepository$SeatView(
                s.id, s.sectionCode, s.rowLabel, s.seatNumber, s.priceCents, s.status)
            from Seat s where s.eventId = :eventId order by s.id""")
    List<SeatView> map(UUID eventId);

    record Availability(UUID eventId, long total, long available) {}

    @Query("""
            select new com.seatrush.bookings.SeatRepository$Availability(
                s.eventId, count(s), sum(case when s.status = com.seatrush.bookings.Seat.Status.AVAILABLE then 1 else 0 end))
            from Seat s where s.eventId in :eventIds group by s.eventId""")
    List<Availability> availability(Collection<UUID> eventIds);
}

interface BookingRepository extends JpaRepository<Booking, UUID> {
    @Query("select b from Booking b join fetch b.event left join fetch b.seats s left join fetch s.seat where b.id = :id")
    Optional<Booking> load(UUID id);

    @Query("""
            select distinct b from Booking b join fetch b.event left join fetch b.seats s left join fetch s.seat
            where b.userId = :userId order by b.createdAt desc""")
    List<Booking> ownedBy(String userId);

    /** Confirm, cancel and expire all take this row lock first, so exactly one of them decides the outcome. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> lock(UUID id);

    @Query(nativeQuery = true, value = """
            select id from booking where status = 'PENDING' and expires_at < :now order by expires_at limit 100""")
    List<UUID> overdue(Instant now);
}

interface BookingSeatRepository extends JpaRepository<BookingSeat, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<BookingSeat> findByTicketCode(String code);
}
