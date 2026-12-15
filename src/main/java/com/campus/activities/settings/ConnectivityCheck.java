package com.campus.activities.settings;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Function;

import org.springframework.stereotype.Service;

@Service
class ConnectivityCheck {

    private final Clock clock;
    private Ticket current;
    private boolean received;

    ConnectivityCheck(Clock clock) {
        this.clock = clock;
    }

    // Only one short-lived test is active for this installation.
    synchronized Ticket generate(Function<String, String> link) {
        String token = UUID.randomUUID().toString();
        current = new Ticket(token, link.apply(token), clock.instant().plusSeconds(300));
        received = false;
        return current;
    }

    synchronized void invalidate() {
        current = null;
    }

    synchronized State state(String token) {
        if (current == null || !current.token().equals(token)) {
            return State.INVALID;
        }
        if (!clock.instant().isBefore(current.expires())) {
            return State.EXPIRED;
        }
        return received ? State.RECEIVED : State.WAITING;
    }

    synchronized boolean visit(String token) {
        if (!state(token).valid()) {
            return false;
        }
        received = true;
        return true;
    }

    synchronized String url(String token) {
        return state(token).valid() ? current.url() : null;
    }

    record Ticket(String token, String url, Instant expires) {}

    enum State {
        WAITING, RECEIVED, EXPIRED, INVALID;

        boolean valid() {
            return this == WAITING || this == RECEIVED;
        }
    }
}
