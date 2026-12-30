package com.seatrush.bookings;

import org.springframework.test.context.TestPropertySource;

/** Same rush with the Redis lock switched off: the database guards must be enough on their own. */
@TestPropertySource(properties = "seatrush.holds.redis-lock-enabled=false")
class ConcurrentHoldWithoutRedisTest extends ConcurrentHoldTest {}
