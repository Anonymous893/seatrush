package com.seatrush.events;

import com.seatrush.common.events.DomainEvent.EventPublished;
import com.seatrush.common.events.Topics;
import com.seatrush.common.messaging.Outbox;
import com.seatrush.common.security.CurrentUser;
import com.seatrush.common.web.ApiException;
import com.seatrush.events.EventDtos.CreateEvent;
import com.seatrush.events.EventDtos.EventDetail;
import com.seatrush.events.EventDtos.EventSummary;
import com.seatrush.events.EventDtos.PageView;
import com.seatrush.events.EventDtos.VenueView;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class EventService {
    static final String SEARCH_CACHE = "event-search";
    static final String DETAIL_CACHE = "event-detail";

    private final EventRepository events;
    private final VenueRepository venues;
    private final Outbox outbox;

    EventService(EventRepository events, VenueRepository venues, Outbox outbox) {
        this.events = events;
        this.venues = venues;
        this.outbox = outbox;
    }

    @Cacheable(SEARCH_CACHE)
    public PageView<EventSummary> search(String q, String category, int page, int size) {
        var result = events.search(q.strip(), category, PageRequest.of(page, size));
        return new PageView<>(result.map(EventSummary::of).toList(), page, result.getTotalPages(),
                result.getTotalElements());
    }

    /** Only published events reach this cache, so it never needs to know who is asking. */
    @Cacheable(DETAIL_CACHE)
    public EventDetail published(UUID id) {
        return events.findById(id).filter(e -> e.getStatus() == Event.Status.PUBLISHED).map(EventDetail::of)
                .orElseThrow(() -> ApiException.notFound("Event"));
    }

    public List<EventSummary> ownedBy(CurrentUser user) {
        return events.findByOrganizerIdOrderByStartsAtDesc(user.id()).stream().map(EventSummary::of).toList();
    }

    public List<VenueView> venues() {
        return venues.findAll().stream().map(VenueView::of).toList();
    }

    @Transactional
    public EventDetail create(CreateEvent request, CurrentUser organizer) {
        Venue venue = venues.findById(request.venueId()).orElseThrow(() -> ApiException.notFound("Venue"));
        Set<String> sections = venue.getSections().stream().map(Venue.Section::code).collect(Collectors.toSet());
        if (!sections.equals(request.prices().keySet())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PRICES_DO_NOT_MATCH_VENUE",
                    "Set one price for every section of the venue", Map.of("sections", sections));
        }
        return EventDetail.of(events.save(new Event(request.title().strip(), request.description().strip(),
                request.category(), venue, organizer.id(), organizer.name(), request.startsAt(), request.prices())));
    }

    /** Puts the event on sale. Booking-service creates the seat inventory when it receives the message. */
    @Transactional
    @CacheEvict(cacheNames = SEARCH_CACHE, allEntries = true)
    public EventDetail publish(UUID id, CurrentUser user) {
        Event event = managed(id, user);
        if (event.getStatus() == Event.Status.PUBLISHED) {
            return EventDetail.of(event);
        }
        event.publish();
        outbox.publish(Topics.EVENTS, id, new EventPublished(id, event.getTitle(), event.getOrganizerId(),
                event.getVenue().getName(), event.getStartsAt(), "USD",
                event.getVenue().getSections().stream()
                        .map(s -> new EventPublished.Section(s.code(), s.name(), s.rows(), s.seatsPerRow(),
                                event.getPrices().get(s.code())))
                        .toList()));
        return EventDetail.of(event);
    }

    @Transactional
    @CacheEvict(cacheNames = {SEARCH_CACHE, DETAIL_CACHE}, allEntries = true)
    public EventDetail attachImage(UUID id, String key, CurrentUser user) {
        Event event = managed(id, user);
        event.attachImage(key);
        return EventDetail.of(event);
    }

    public Event managed(UUID id, CurrentUser user) {
        Event event = events.findById(id).orElseThrow(() -> ApiException.notFound("Event"));
        if (!user.canManage(event.getOrganizerId())) {
            throw ApiException.forbidden("Only the organizer can change this event");
        }
        return event;
    }

    public String imageKey(UUID id) {
        return events.findById(id).map(Event::getImageKey).orElseThrow(() -> ApiException.notFound("Image"));
    }
}
