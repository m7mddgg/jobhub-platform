package com.jobs.jobhub.Config;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LimitedPasswordEncoderTest {
    @Test
    void refusesExtraWorkInsteadOfUsingEveryThread() throws Exception {
        var slow = mock(PasswordEncoder.class);
        var started = new CountDownLatch(8);
        var finish = new CountDownLatch(1);
        when(slow.matches(any(), any())).then(call -> {
            started.countDown();
            finish.await();
            return true;
        });
        var encoder = new LimitedPasswordEncoder(slow);
        var pool = Executors.newFixedThreadPool(8);
        var waiting = new ArrayList<Future<Boolean>>();
        for (int i = 0; i < 8; i++) waiting.add(pool.submit(() -> encoder.matches("a", "b")));
        started.await();
        assertEquals(503, assertThrows(ResponseStatusException.class, () -> encoder.encode("a")).getStatusCode().value());
        finish.countDown();
        for (var one : waiting) assertTrue(one.get());
        pool.shutdown();
        assertDoesNotThrow(() -> encoder.encode("a"));
    }
}
