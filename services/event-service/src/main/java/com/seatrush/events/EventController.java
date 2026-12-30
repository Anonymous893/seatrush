package com.seatrush.events;

import com.seatrush.common.security.CurrentUser;
import com.seatrush.common.web.ApiException;
import com.seatrush.events.EventDtos.CreateEvent;
import com.seatrush.events.EventDtos.EventDetail;
import com.seatrush.events.EventDtos.EventSummary;
import com.seatrush.events.EventDtos.PageView;
import com.seatrush.events.EventDtos.VenueView;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api")
class EventController {
    private static final String ORGANIZER = "hasAnyRole('ORGANIZER', 'ADMIN')";
    private static final Set<String> IMAGE_TYPES = Set.of("image/png", "image/jpeg", "image/webp");

    private final EventService events;
    private final ImageStorage images;

    EventController(EventService events, ImageStorage images) {
        this.events = events;
        this.images = images;
    }

    @GetMapping("/events")
    PageView<EventSummary> search(@RequestParam(defaultValue = "") String q,
                                  @RequestParam(required = false) Event.Category category,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "12") int size) {
        return events.search(q, category == null ? "" : category.name(), Math.max(page, 0), Math.clamp(size, 1, 50));
    }

    @GetMapping("/events/{id}")
    EventDetail get(@PathVariable UUID id) {
        return events.published(id);
    }

    @GetMapping("/venues")
    List<VenueView> venues() {
        return events.venues();
    }

    @GetMapping("/organizer/events")
    @PreAuthorize(ORGANIZER)
    List<EventSummary> mine(@AuthenticationPrincipal Jwt jwt) {
        return events.ownedBy(CurrentUser.from(jwt));
    }

    @PostMapping("/events")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(ORGANIZER)
    EventDetail create(@Valid @RequestBody CreateEvent request, @AuthenticationPrincipal Jwt jwt) {
        return events.create(request, CurrentUser.from(jwt));
    }

    @PostMapping("/events/{id}/publish")
    @PreAuthorize(ORGANIZER)
    EventDetail publish(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return events.publish(id, CurrentUser.from(jwt));
    }

    @PostMapping("/events/{id}/image")
    @PreAuthorize(ORGANIZER)
    EventDetail upload(@PathVariable UUID id, @RequestParam MultipartFile file, @AuthenticationPrincipal Jwt jwt)
            throws IOException {
        if (file.getContentType() == null || !IMAGE_TYPES.contains(file.getContentType())) {
            throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "IMAGE_TYPE", "Upload a PNG, JPEG or WebP image");
        }
        CurrentUser user = CurrentUser.from(jwt);
        events.managed(id, user); // Check ownership before storing anything.
        String key = "events/%s/%s".formatted(id, UUID.randomUUID());
        images.store(key, file.getBytes(), file.getContentType());
        return events.attachImage(id, key, user);
    }

    @GetMapping("/events/{id}/image")
    ResponseEntity<byte[]> image(@PathVariable UUID id) {
        var image = images.load(events.imageKey(id));
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(image.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic()).body(image.bytes());
    }
}
