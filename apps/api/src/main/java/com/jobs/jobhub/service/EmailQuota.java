package com.jobs.jobhub.service;

import com.jobs.jobhub.model.SentEmail;
import com.jobs.jobhub.model.SentEmail.Kind;
import com.jobs.jobhub.repository.SentEmailRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;

// A personal Gmail account can send 100 emails a day, so each kind has its own share. The database keeps the count,
// because the server forgets everything in its memory when it goes to sleep.
@Service
public class EmailQuota {
    private static final Duration DAY = Duration.ofDays(1);
    private final SentEmailRepository emails;

    public EmailQuota(SentEmailRepository emails) {
        this.emails = emails;
    }

    public static int limit(Kind kind) {
        return kind == Kind.SIGN_UP ? 50 : 40;
    }

    public int sent(Kind kind) {
        return emails.countByKindAndSentAtAfter(kind, Instant.now().minus(DAY));
    }

    public void use(Kind kind) {
        if (sent(kind) >= limit(kind)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "No emails left today");
        }
        Instant now = Instant.now();
        emails.deleteUntil(now.minus(DAY));
        emails.save(new SentEmail(kind, now));
    }
}
