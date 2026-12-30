package com.seatrush.bookings;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
class EventSectionNames {
    private record Section(String code, String name) {}

    private final JdbcClient jdbc;

    EventSectionNames(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Map<String, String> of(UUID eventId) {
        return jdbc.sql("select code, name from event_section where event_id = ?").param(eventId)
                .query(Section.class).stream().collect(Collectors.toMap(Section::code, Section::name));
    }
}
