package com.seatrush.bookings;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BookingApiTest extends IntegrationTest {
    @Autowired MockMvc mvc;

    @Test
    void seatMapIsPublicButBookingNeedsALogin() throws Exception {
        mvc.perform(get("/api/seat-maps/{id}", eventId)).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(20))).andExpect(jsonPath("$[0].status").value("AVAILABLE"));
        mvc.perform(post("/api/bookings").header("Idempotency-Key", key()).contentType(MediaType.APPLICATION_JSON)
                .content(request(seatIds.getFirst()))).andExpect(status().isUnauthorized());
    }

    @Test
    void takenSeatReturnsAProblemThatNamesTheSeat() throws Exception {
        Long seat = seatIds.getFirst();
        bookings.hold(eventId, java.util.List.of(seat), key(), buyer(1));

        mvc.perform(post("/api/bookings").with(as("someone-else")).header("Idempotency-Key", key())
                        .contentType(MediaType.APPLICATION_JSON).content(request(seat)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEATS_TAKEN"))
                .andExpect(jsonPath("$.seatIds[0]").value(seat));
    }

    @Test
    void buyersCannotSeeEachOthersBookings() throws Exception {
        var booking = bookings.hold(eventId, seatIds.subList(0, 1), key(), buyer(1));
        mvc.perform(get("/api/bookings/{id}", booking.id()).with(as("someone-else"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/bookings/{id}", booking.id()).with(as("buyer-1"))).andExpect(status().isOk());
    }

    @Test
    void ticketIsAdmittedOnceAndOnlyByItsOrganizer() throws Exception {
        var booking = bookings.hold(eventId, seatIds.subList(0, 1), key(), buyer(1));
        ledger.confirm(booking.id());
        String code = bookings.get(booking.id(), buyer(1)).seats().getFirst().ticketCode();

        mvc.perform(post("/api/tickets/{c}/check-in", code).with(as("buyer-1"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/tickets/{c}/check-in", code).with(organizer("other"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/tickets/{c}/check-in", code).with(organizer(ORGANIZER))).andExpect(status().isOk())
                .andExpect(jsonPath("$.section").value("Floor"));
        mvc.perform(post("/api/tickets/{c}/check-in", code).with(organizer(ORGANIZER)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_CHECKED_IN"));
    }

    @Test
    void reportAddsUpWhatWasSold() throws Exception {
        var booking = bookings.hold(eventId, seatIds.subList(0, 3), key(), buyer(1));
        ledger.confirm(booking.id());
        bookings.hold(eventId, seatIds.subList(3, 5), key(), buyer(2));

        mvc.perform(get("/api/analytics/events/{id}", eventId).with(organizer(ORGANIZER))).andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.sold").value(3))
                .andExpect(jsonPath("$.summary.revenueCents").value(15_000))
                .andExpect(jsonPath("$.sections[0].held").value(2))
                .andExpect(jsonPath("$.daily", hasSize(14)))
                .andExpect(jsonPath("$.daily[13].tickets").value(3));
        mvc.perform(get("/api/analytics/events/{id}", eventId).with(organizer("other"))).andExpect(status().isNotFound());
    }

    private String request(Long seat) {
        return "{\"eventId\":\"%s\",\"seatIds\":[%d]}".formatted(eventId, seat);
    }

    private static JwtRequestPostProcessor as(String user) {
        return jwt().jwt(j -> j.subject(user).claim("email", user + "@example.test").claim("name", user));
    }

    private static JwtRequestPostProcessor organizer(String user) {
        return as(user).authorities(new SimpleGrantedAuthority("ROLE_ORGANIZER"));
    }
}
