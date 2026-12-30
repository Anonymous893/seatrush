package com.seatrush.bookings;

import com.seatrush.common.security.CurrentUser;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

@Entity
public class Booking implements Persistable<UUID> {
    public enum Status { PENDING, CONFIRMED, EXPIRED, CANCELLED }

    @Id
    private UUID id;
    private String reference;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id")
    private EventSnapshot event;
    private String userId;
    private String userEmail;
    private String userName;
    @Enumerated(EnumType.STRING)
    private Status status = Status.PENDING;
    private long totalCents;
    private String idempotencyKey;
    private Instant createdAt;
    private Instant expiresAt;
    private Instant confirmedAt;
    @OneToMany(mappedBy = "booking", cascade = CascadeType.PERSIST)
    @OrderBy("id")
    private List<BookingSeat> seats = new ArrayList<>();
    @Transient
    private boolean fresh;

    protected Booking() {}

    /** Moves the seats to HELD and starts the countdown. */
    Booking(UUID id, String reference, EventSnapshot event, CurrentUser buyer, String idempotencyKey,
            List<Seat> seats, Instant now, Duration hold) {
        this.id = id;
        this.reference = reference;
        this.event = event;
        this.userId = buyer.id();
        this.userEmail = buyer.email();
        this.userName = buyer.name();
        this.idempotencyKey = idempotencyKey;
        this.createdAt = now;
        this.expiresAt = now.plus(hold);
        this.fresh = true;
        for (Seat seat : seats) {
            seat.moveTo(Seat.Status.HELD);
            this.seats.add(new BookingSeat(this, seat));
            this.totalCents += seat.getPriceCents();
        }
    }

    void confirm(Instant now, Supplier<String> ticketCodes) {
        this.status = Status.CONFIRMED;
        this.confirmedAt = now;
        for (BookingSeat s : seats) {
            s.getSeat().moveTo(Seat.Status.SOLD);
            s.issueTicket(ticketCodes.get());
        }
    }

    /** Ends the booking as EXPIRED or CANCELLED and puts the seats back on sale. */
    void end(Status outcome) {
        this.status = outcome;
        for (BookingSeat s : seats) {
            s.getSeat().moveTo(Seat.Status.AVAILABLE);
            s.release();
        }
    }

    List<Long> seatIds() {
        return seats.stream().map(s -> s.getSeat().getId()).toList();
    }

    @Override
    public UUID getId() { return id; }

    @Override
    public boolean isNew() { return fresh; }

    public String getReference() { return reference; }

    public EventSnapshot getEvent() { return event; }

    public String getUserId() { return userId; }

    public String getUserEmail() { return userEmail; }

    public String getUserName() { return userName; }

    public Status getStatus() { return status; }

    public long getTotalCents() { return totalCents; }

    public Instant getCreatedAt() { return createdAt; }

    public Instant getExpiresAt() { return expiresAt; }

    public List<BookingSeat> getSeats() { return seats; }
}
