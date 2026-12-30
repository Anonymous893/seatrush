package com.seatrush.bookings;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("seatrush.holds")
public record HoldSettings(Duration duration, int maxSeats, boolean redisLockEnabled) {}
