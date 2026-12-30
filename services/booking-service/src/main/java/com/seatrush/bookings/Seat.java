package com.seatrush.bookings;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Version;

import java.util.UUID;

@Entity
public class Seat {
    public enum Status { AVAILABLE, HELD, SOLD }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private UUID eventId;
    private String sectionCode;
    private String rowLabel;
    private int seatNumber;
    private long priceCents;
    @Enumerated(EnumType.STRING)
    private Status status;
    /** Two transactions that both read AVAILABLE cannot both write HELD: the second one sees a newer version. */
    @Version
    private long version;

    protected Seat() {}

    void moveTo(Status next) { this.status = next; }

    public Long getId() { return id; }

    public UUID getEventId() { return eventId; }

    public String getSectionCode() { return sectionCode; }

    public String getRowLabel() { return rowLabel; }

    public int getSeatNumber() { return seatNumber; }

    public long getPriceCents() { return priceCents; }

    public Status getStatus() { return status; }
}
