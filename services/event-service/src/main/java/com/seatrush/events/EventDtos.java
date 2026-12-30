package com.seatrush.events;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class EventDtos {
    private EventDtos() {}

    public record CreateEvent(@NotBlank @Size(max = 120) String title,
                              @NotBlank @Size(max = 4000) String description,
                              @NotNull Event.Category category,
                              @NotNull UUID venueId,
                              @NotNull @Future Instant startsAt,
                              @NotEmpty Map<@NotBlank String, @NotNull @Positive Long> prices) {}

    public record EventSummary(UUID id, String title, Event.Category category, String venueName, String city,
                               Instant startsAt, Event.Status status, long minPriceCents, long maxPriceCents,
                               String imageUrl) {
        static EventSummary of(Event e) {
            return new EventSummary(e.getId(), e.getTitle(), e.getCategory(), e.getVenue().getName(),
                    e.getVenue().getCity(), e.getStartsAt(), e.getStatus(), Collections.min(e.getPrices().values()),
                    Collections.max(e.getPrices().values()), imagePath(e));
        }
    }

    public record EventDetail(UUID id, String title, String description, Event.Category category, VenueView venue,
                              String organizerId, String organizerName, Instant startsAt, Event.Status status,
                              Map<String, Long> prices, String imageUrl) {
        static EventDetail of(Event e) {
            return new EventDetail(e.getId(), e.getTitle(), e.getDescription(), e.getCategory(),
                    VenueView.of(e.getVenue()), e.getOrganizerId(), e.getOrganizerName(), e.getStartsAt(),
                    e.getStatus(), Map.copyOf(e.getPrices()), imagePath(e));
        }
    }

    public record VenueView(UUID id, String name, String city, String address, int capacity,
                            List<Venue.Section> sections) {
        static VenueView of(Venue v) {
            return new VenueView(v.getId(), v.getName(), v.getCity(), v.getAddress(),
                    v.getSections().stream().mapToInt(Venue.Section::capacity).sum(), List.copyOf(v.getSections()));
        }
    }

    public record PageView<T>(List<T> items, int page, int totalPages, long totalItems) {}

    private static String imagePath(Event e) {
        return e.getImageKey() == null ? null : "/api/events/" + e.getId() + "/image";
    }
}
