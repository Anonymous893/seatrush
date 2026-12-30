package com.seatrush.bookings;

import com.seatrush.common.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
class BookingController {
    private static final String ORGANIZER = "hasAnyRole('ORGANIZER', 'ADMIN')";

    record HoldRequest(@NotNull UUID eventId, @NotEmpty List<@NotNull Long> seatIds) {}

    private final BookingService bookings;
    private final SeatRepository seats;
    private final TicketService tickets;
    private final AnalyticsService analytics;

    BookingController(BookingService bookings, SeatRepository seats, TicketService tickets,
                      AnalyticsService analytics) {
        this.bookings = bookings;
        this.seats = seats;
        this.tickets = tickets;
        this.analytics = analytics;
    }

    @GetMapping("/seat-maps/{eventId}")
    List<SeatRepository.SeatView> seatMap(@PathVariable UUID eventId) {
        return seats.map(eventId);
    }

    @GetMapping("/seat-maps/availability")
    List<SeatRepository.Availability> availability(@RequestParam @Size(max = 50) List<UUID> eventIds) {
        return seats.availability(eventIds);
    }

    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    BookingView hold(@Valid @RequestBody HoldRequest request,
                     @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 100) String key,
                     @AuthenticationPrincipal Jwt jwt) {
        return bookings.hold(request.eventId(), request.seatIds(), key, CurrentUser.from(jwt));
    }

    @GetMapping("/bookings")
    List<BookingView> mine(@AuthenticationPrincipal Jwt jwt) {
        return bookings.ownedBy(CurrentUser.from(jwt));
    }

    @GetMapping("/bookings/{id}")
    BookingView get(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return bookings.get(id, CurrentUser.from(jwt));
    }

    @DeleteMapping("/bookings/{id}")
    BookingView cancel(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return bookings.cancel(id, CurrentUser.from(jwt));
    }

    @PostMapping("/tickets/{code}/check-in")
    @PreAuthorize(ORGANIZER)
    TicketService.Admission checkIn(@PathVariable String code, @AuthenticationPrincipal Jwt jwt) {
        return tickets.checkIn(code, CurrentUser.from(jwt));
    }

    @GetMapping("/analytics/overview")
    @PreAuthorize(ORGANIZER)
    AnalyticsService.Overview overview(@AuthenticationPrincipal Jwt jwt) {
        return analytics.overview(CurrentUser.from(jwt));
    }

    @GetMapping("/analytics/events/{eventId}")
    @PreAuthorize(ORGANIZER)
    AnalyticsService.EventReport report(@PathVariable UUID eventId, @AuthenticationPrincipal Jwt jwt) {
        return analytics.event(eventId, CurrentUser.from(jwt));
    }
}
