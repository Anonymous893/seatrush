package com.seatrush.bookings;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Distributed seat locks. They turn a stampede away in one Redis round trip, before it reaches Postgres. They are an
 * optimisation and not the source of truth: if Redis is down we carry on, and the seat version column decides.
 */
@Component
public class SeatLocks {
    private static final Logger log = LoggerFactory.getLogger(SeatLocks.class);
    private static final Duration GRACE = Duration.ofSeconds(15);

    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> ACQUIRE =
            RedisScript.of(new ClassPathResource("scripts/acquire-seats.lua"), List.class);
    private static final RedisScript<Long> RELEASE =
            RedisScript.of(new ClassPathResource("scripts/release-seats.lua"), Long.class);

    private final StringRedisTemplate redis;
    private final HoldSettings settings;

    SeatLocks(StringRedisTemplate redis, HoldSettings settings) {
        this.redis = redis;
        this.settings = settings;
    }

    /** Returns the seats somebody else holds. An empty list means the caller now owns every lock. */
    public List<Long> acquire(UUID eventId, List<Long> seatIds, UUID owner) {
        if (!settings.redisLockEnabled()) {
            return List.of();
        }
        try {
            List<?> taken = redis.execute(ACQUIRE, keys(eventId, seatIds), owner.toString(),
                    String.valueOf(settings.duration().plus(GRACE).toMillis()));
            return taken.stream().map(i -> seatIds.get(((Number) i).intValue())).toList();
        } catch (DataAccessException e) {
            log.warn("Redis is unavailable, relying on the database to guard seats: {}", e.getMessage());
            return List.of();
        }
    }

    public void release(UUID eventId, List<Long> seatIds, UUID owner) {
        if (!settings.redisLockEnabled()) {
            return;
        }
        try {
            redis.execute(RELEASE, keys(eventId, seatIds), owner.toString());
        } catch (DataAccessException e) {
            log.warn("Could not release seat locks, they will time out: {}", e.getMessage());
        }
    }

    /** The braces are a Redis Cluster hash tag: all seats of an event share a slot, so the script can span them. */
    private static List<String> keys(UUID eventId, List<Long> seatIds) {
        return seatIds.stream().map(id -> "seat:{" + eventId + "}:" + id).toList();
    }
}
