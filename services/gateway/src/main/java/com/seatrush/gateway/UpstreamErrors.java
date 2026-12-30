package com.seatrush.gateway;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.io.IOException;

/** A service that is down or restarting is a 503 that is worth retrying, and not a bug in the gateway. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class UpstreamErrors implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        return chain.filter(exchange).onErrorMap(IOException.class, e -> new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE, "This part of SeatRush is not available right now", e));
    }
}
