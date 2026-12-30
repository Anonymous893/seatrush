package com.seatrush.events;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class EventApiTest {
    private static final String BLACK_BOX = "0b8f6c1e-0000-4000-8000-000000000002";

    @Container @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");
    @Container @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);
    @Container @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.1");

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    @Test
    void draftIsHiddenUntilPublishedAndThenSearchable() throws Exception {
        String id = create("Midnight Accordion Orchestra", "{\"FRT\":9000,\"BCK\":4500}");
        mvc.perform(get("/api/events/{id}", id)).andExpect(status().isNotFound());

        // Fill the search cache first, to show that publishing clears it.
        mvc.perform(get("/api/events").param("q", "accordion")).andExpect(jsonPath("$.items", hasSize(0)));
        mvc.perform(post("/api/events/{id}/publish", id).with(organizer("o1"))).andExpect(status().isOk());

        for (int cachedAndUncached = 0; cachedAndUncached < 2; cachedAndUncached++) {
            mvc.perform(get("/api/events").param("q", "accordions")).andExpect(jsonPath("$.items", hasSize(1)))
                    .andExpect(jsonPath("$.items[0].minPriceCents").value(4500));
            mvc.perform(get("/api/events/{id}", id)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.venue.capacity").value(156))
                    .andExpect(jsonPath("$.venue.sections[1].name").value("Back"));
        }
        assertThat(jdbc.sql("select count(*) from outbox_event where message_key = ?").param(id)
                .query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void onlyTheOwnerMayPublish() throws Exception {
        String id = create("Private Rehearsal", "{\"FRT\":9000,\"BCK\":4500}");
        mvc.perform(post("/api/events/{id}/publish", id).with(organizer("o2"))).andExpect(status().isForbidden());
    }

    @Test
    void attendeesCannotCreateEvents() throws Exception {
        mvc.perform(post("/api/events").with(jwt()).contentType(MediaType.APPLICATION_JSON)
                .content(body("Nope", "{\"FRT\":1,\"BCK\":1}"))).andExpect(status().isForbidden());
    }

    @Test
    void invalidEventsAreExplained() throws Exception {
        mvc.perform(post("/api/events").with(organizer("o1")).contentType(MediaType.APPLICATION_JSON)
                        .content(body("", "{\"FRT\":1,\"BCK\":1}")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.title").exists());
        mvc.perform(post("/api/events").with(organizer("o1")).contentType(MediaType.APPLICATION_JSON)
                        .content(body("Missing a price", "{\"FRT\":100}")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("PRICES_DO_NOT_MATCH_VENUE"));
    }

    private String create(String title, String prices) throws Exception {
        var response = mvc.perform(post("/api/events").with(organizer("o1")).contentType(MediaType.APPLICATION_JSON)
                .content(body(title, prices))).andExpect(status().isCreated()).andReturn().getResponse();
        return JsonPath.read(response.getContentAsString(), "$.id");
    }

    private static String body(String title, String prices) {
        return """
                {"title":"%s","description":"A test event","category":"MUSIC","venueId":"%s","startsAt":"%s","prices":%s}
                """.formatted(title, BLACK_BOX, Instant.now().plus(10, ChronoUnit.DAYS), prices);
    }

    private static JwtRequestPostProcessor organizer(String id) {
        return jwt().jwt(j -> j.subject(id).claim("name", "Org " + id))
                .authorities(new SimpleGrantedAuthority("ROLE_ORGANIZER"));
    }
}
