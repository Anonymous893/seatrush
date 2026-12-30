package com.seatrush.events;

import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;

import java.util.List;
import java.util.UUID;

@Entity
public class Venue {
    @Id
    private UUID id;
    private String name;
    private String city;
    private String address;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "venue_section", joinColumns = @JoinColumn(name = "venue_id"))
    @OrderColumn(name = "position")
    private List<Section> sections;

    @Embeddable
    public record Section(String code, String name, int tier, @Column(name = "row_count") int rows, int seatsPerRow,
                          int innerRadius, int startAngle, int endAngle) {
        int capacity() {
            return rows * seatsPerRow;
        }
    }

    protected Venue() {}

    public UUID getId() { return id; }

    public String getName() { return name; }

    public String getCity() { return city; }

    public String getAddress() { return address; }

    public List<Section> getSections() { return sections; }
}
