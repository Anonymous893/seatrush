package com.seatrush.events;

import com.seatrush.common.security.CurrentUser;
import com.seatrush.events.EventDtos.CreateEvent;
import net.datafaker.Faker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.stream.Collectors;

/** Fills an empty catalog with fake events so the stack looks alive after "docker compose up". */
@Component
@Profile("demo")
class DemoCatalog implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoCatalog.class);
    /** Matches the fixed id of the "olivia" user in infra/keycloak/realm.json. */
    private static final CurrentUser ORGANIZER = new CurrentUser("11111111-1111-4111-8111-111111111111",
            "olivia@seatrush.test", "Olivia Organizer", false);
    private static final int EVENTS = 24;

    private final EventRepository repository;
    private final EventService events;

    DemoCatalog(EventRepository repository, EventService events) {
        this.repository = repository;
        this.events = events;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }
        var random = new Random(42);
        var faker = new Faker(Locale.ENGLISH, random);
        List<EventDtos.VenueView> venues = events.venues();
        var categories = Event.Category.values();
        for (int i = 0; i < EVENTS; i++) {
            var category = categories[i % categories.length];
            var venue = venues.get(random.nextInt(venues.size()));
            long base = 1500 + 500L * random.nextInt(8);
            var prices = venue.sections().stream().collect(Collectors.toMap(Venue.Section::code,
                    s -> Math.max(1000, base * (5 - s.tier()))));
            Instant startsAt = Instant.now().truncatedTo(ChronoUnit.DAYS).plus(3 + i * 2L, ChronoUnit.DAYS)
                    .atOffset(ZoneOffset.UTC).with(LocalTime.of(23, i % 2 == 0 ? 0 : 30)).toInstant();
            var event = events.create(new CreateEvent(title(category, faker), description(category, faker, venue.name()),
                    category, venue.id(), startsAt, prices), ORGANIZER);
            events.publish(event.id(), ORGANIZER);
        }
        log.info("Created {} demo events", EVENTS);
    }

    private static String title(Event.Category category, Faker faker) {
        return switch (category) {
            case MUSIC -> "The " + capitalize(faker.color().name()) + " " + capitalize(faker.animal().name()) + "s: Live";
            case SPORTS -> faker.address().city() + " " + capitalize(faker.animal().name()) + "s vs. Terrapins";
            case THEATER -> "The " + capitalize(faker.word().adjective()) + " " + capitalize(faker.word().noun());
            case COMEDY -> faker.name().firstName() + " " + faker.name().lastName() + ": Mostly Kidding";
            case TECH -> capitalize(faker.word().noun()) + "Conf " + (Instant.now().atOffset(ZoneOffset.UTC).getYear() + 1);
            case COMMUNITY -> faker.address().city() + " Night Market";
        };
    }

    private static String description(Event.Category category, Faker faker, String venue) {
        String kind = switch (category) {
            case MUSIC -> "One night, two sets and a full band on the biggest tour of their career.";
            case SPORTS -> "A rivalry game with everything on the line. Doors open 90 minutes before the start.";
            case THEATER -> "A sharp new production with a live score. Runs two hours with one intermission.";
            case COMEDY -> "An hour of brand new stand-up, plus two surprise openers.";
            case TECH -> "A day of talks and hands-on sessions from engineers who build at scale.";
            case COMMUNITY -> "Local food, live music and makers from around the neighborhood.";
        };
        return kind + " Hosted at " + venue + " by " + faker.company().name() + ".";
    }

    private static String capitalize(String text) {
        return java.util.Arrays.stream(text.split("\\s+"))
                .map(w -> Character.toUpperCase(w.charAt(0)) + w.substring(1)).collect(Collectors.joining(" "));
    }
}
