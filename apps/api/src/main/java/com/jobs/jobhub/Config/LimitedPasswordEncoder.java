package com.jobs.jobhub.Config;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

// Checking a password is slow on purpose. A flood of sign-ins may not use every thread, so the other pages still work.
class LimitedPasswordEncoder implements PasswordEncoder {
    private final PasswordEncoder encoder;
    private final Semaphore places = new Semaphore(8);

    LimitedPasswordEncoder(PasswordEncoder encoder) {
        this.encoder = encoder;
    }

    @Override
    public String encode(CharSequence password) {
        return limited(() -> encoder.encode(password));
    }

    @Override
    public boolean matches(CharSequence password, String hash) {
        return limited(() -> encoder.matches(password, hash));
    }

    private <T> T limited(Supplier<T> work) {
        if (!places.tryAcquire()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Too many sign-ins at once");
        try {
            return work.get();
        } finally {
            places.release();
        }
    }
}
