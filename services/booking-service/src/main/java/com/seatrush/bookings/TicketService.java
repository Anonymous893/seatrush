package com.seatrush.bookings;

import com.seatrush.common.security.CurrentUser;
import com.seatrush.common.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpStatus;

@Service
public class TicketService {
    public record Admission(String attendee, String eventTitle, String section, String row, int number,
                            Instant checkedInAt) {}

    private final BookingSeatRepository tickets;
    private final EventSectionNames sectionNames;

    TicketService(BookingSeatRepository tickets, EventSectionNames sectionNames) {
        this.tickets = tickets;
        this.sectionNames = sectionNames;
    }

    /** The row is locked while we check it, so two scanners cannot admit the same ticket. */
    @Transactional
    public Admission checkIn(String code, CurrentUser staff) {
        BookingSeat ticket = tickets.findByTicketCode(code).filter(BookingSeat::isActive)
                .orElseThrow(() -> ApiException.notFound("Ticket"));
        EventSnapshot event = ticket.getBooking().getEvent();
        if (!staff.canManage(event.getOrganizerId())) {
            throw ApiException.forbidden("This ticket is for another organizer's event");
        }
        if (ticket.getCheckedInAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_CHECKED_IN", "This ticket was already used",
                    Map.of("checkedInAt", ticket.getCheckedInAt()));
        }
        ticket.checkIn(Instant.now());
        Seat seat = ticket.getSeat();
        return new Admission(ticket.getBooking().getUserName(), event.getTitle(),
                sectionNames.of(event.getEventId()).get(seat.getSectionCode()), seat.getRowLabel(),
                seat.getSeatNumber(), ticket.getCheckedInAt());
    }
}
