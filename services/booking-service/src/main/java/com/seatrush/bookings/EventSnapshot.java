package com.seatrush.bookings;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

import java.time.Instant;
import java.util.UUID;

@Entity
public class EventSnapshot {
    @Id
    private UUID eventId;
    private String title;
    private String organizerId;
    private String venueName;
    private Instant startsAt;
    private String currency;

    protected EventSnapshot() {}

    public UUID getEventId() { return eventId; }

    public String getTitle() { return title; }

    public String getOrganizerId() { return organizerId; }

    public String getVenueName() { return venueName; }

    public Instant getStartsAt() { return startsAt; }

    public String getCurrency() { return currency; }
}
