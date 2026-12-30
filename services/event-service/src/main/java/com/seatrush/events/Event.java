package com.seatrush.events;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
public class Event {
    public enum Status { DRAFT, PUBLISHED }

    public enum Category { MUSIC, SPORTS, THEATER, COMEDY, TECH, COMMUNITY }

    @Id
    private UUID id;
    private String title;
    private String description;
    @Enumerated(EnumType.STRING)
    private Category category;
    @ManyToOne(fetch = FetchType.LAZY)
    private Venue venue;
    private String organizerId;
    private String organizerName;
    private Instant startsAt;
    @Enumerated(EnumType.STRING)
    private Status status = Status.DRAFT;
    private String imageKey;
    @Version
    private Long version; // Boxed so Spring Data can tell a new event (null) from a stored one.

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "event_price", joinColumns = @JoinColumn(name = "event_id"))
    @MapKeyColumn(name = "section_code")
    @Column(name = "price_cents")
    private Map<String, Long> prices = new HashMap<>();

    protected Event() {}

    public Event(String title, String description, Category category, Venue venue, String organizerId,
                 String organizerName, Instant startsAt, Map<String, Long> prices) {
        this.id = UUID.randomUUID();
        this.title = title;
        this.description = description;
        this.category = category;
        this.venue = venue;
        this.organizerId = organizerId;
        this.organizerName = organizerName;
        this.startsAt = startsAt;
        this.prices = new HashMap<>(prices);
    }

    public void publish() { this.status = Status.PUBLISHED; }

    public void attachImage(String key) { this.imageKey = key; }

    public UUID getId() { return id; }

    public String getTitle() { return title; }

    public String getDescription() { return description; }

    public Category getCategory() { return category; }

    public Venue getVenue() { return venue; }

    public String getOrganizerId() { return organizerId; }

    public String getOrganizerName() { return organizerName; }

    public Instant getStartsAt() { return startsAt; }

    public Status getStatus() { return status; }

    public String getImageKey() { return imageKey; }

    public Map<String, Long> getPrices() { return prices; }
}
