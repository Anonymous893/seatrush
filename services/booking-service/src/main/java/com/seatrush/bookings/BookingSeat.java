package com.seatrush.bookings;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

import java.time.Instant;

@Entity
public class BookingSeat {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    private Booking booking;
    @ManyToOne(fetch = FetchType.LAZY)
    private Seat seat;
    private boolean active = true;
    private String ticketCode;
    private Instant checkedInAt;

    protected BookingSeat() {}

    BookingSeat(Booking booking, Seat seat) {
        this.booking = booking;
        this.seat = seat;
    }

    void release() { this.active = false; }

    void issueTicket(String code) { this.ticketCode = code; }

    void checkIn(Instant at) { this.checkedInAt = at; }

    public Booking getBooking() { return booking; }

    public Seat getSeat() { return seat; }

    public boolean isActive() { return active; }

    public String getTicketCode() { return ticketCode; }

    public Instant getCheckedInAt() { return checkedInAt; }
}
