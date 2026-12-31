package com.jobs.jobhub.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class AttemptLimiterTest {
    private final AttemptLimiter limiter = new AttemptLimiter();

    @Test
    void blocksOnlyTheKeyThatUsedAllItsAttempts() {
        var window = Duration.ofMinutes(15);
        for (int i = 0; i < 3; i++) limiter.use("a", 3, window);
        var error = assertThrows(ResponseStatusException.class, () -> limiter.use("a", 3, window));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, error.getStatusCode());
        assertDoesNotThrow(() -> limiter.use("b", 3, window));
        limiter.forget("a");
        assertDoesNotThrow(() -> limiter.use("a", 3, window));
    }

    @Test
    void aFloodOfNewKeysNeverUnblocksAnOldOne() {
        var window = Duration.ofMinutes(15);
        for (int i = 0; i < 3; i++) limiter.use("guessed", 3, window);
        for (int i = 0; i < 60_000; i++) limiter.use("flood " + i, 3, window);
        assertThrows(ResponseStatusException.class, () -> limiter.use("guessed", 3, window));
    }

    @Test
    void startsAgainAfterTheWindow() {
        limiter.use("a", 1, Duration.ZERO);
        assertDoesNotThrow(() -> limiter.use("a", 1, Duration.ZERO));
    }
}
