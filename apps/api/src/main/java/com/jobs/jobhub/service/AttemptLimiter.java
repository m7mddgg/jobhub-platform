package com.jobs.jobhub.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Slows down password guessing and mass sign-ups. One server runs the API, so memory is enough.
@Component
public class AttemptLimiter {
    private static final int MAX_KEYS = 20_000;

    private record Attempts(int used, Instant resetAt) {}

    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    public void use(String key, int max, Duration window) {
        Instant now = Instant.now();
        if (attempts.size() > MAX_KEYS) attempts.values().removeIf(entry -> !entry.resetAt().isAfter(now));
        if (attempts.size() > MAX_KEYS) attempts.clear();
        var entry = attempts.merge(key, new Attempts(1, now.plus(window)), (old, first) ->
                old.resetAt().isAfter(now) ? new Attempts(old.used() + 1, old.resetAt()) : first);
        if (entry.used() > max) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts");
    }

    public void forget(String key) {
        attempts.remove(key);
    }
}
