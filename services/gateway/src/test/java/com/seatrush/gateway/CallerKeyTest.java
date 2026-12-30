package com.seatrush.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import java.net.InetSocketAddress;

import static org.assertj.core.api.Assertions.assertThat;

class CallerKeyTest {

    private final org.springframework.cloud.gateway.filter.ratelimit.KeyResolver keys = new GatewayConfig().callerKey();

    @Test
    void signedInCallersAreLimitedPerUser() {
        var exchange = MockServerWebExchange.builder(MockServerHttpRequest.get("/api/events"))
                .principal(() -> "alice").build();
        assertThat(keys.resolve(exchange).block()).isEqualTo("user:alice");
    }

    @Test
    void visitorsAreLimitedPerAddress() {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/events")
                .remoteAddress(new InetSocketAddress("203.0.113.7", 1234)));
        assertThat(keys.resolve(exchange).block()).isEqualTo("ip:203.0.113.7");
    }
}
