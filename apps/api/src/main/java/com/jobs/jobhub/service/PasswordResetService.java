package com.jobs.jobhub.service;

import com.jobs.jobhub.model.PasswordReset;
import com.jobs.jobhub.repository.LoginSessionRepository;
import com.jobs.jobhub.repository.PasswordResetRepository;
import com.jobs.jobhub.repository.UserRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@Service
public class PasswordResetService {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final Duration LIFETIME = Duration.ofMinutes(30);
    // A personal Gmail account can send 100 emails a day.
    private static final int EMAILS_PER_DAY = 80;

    private final UserRepository users;
    private final PasswordResetRepository resets;
    private final LoginSessionRepository sessions;
    private final PasswordEncoder passwords;
    private final AttemptLimiter limiter;
    private final ResetMail mail;
    private final SecureRandom random = new SecureRandom();
    // The work happens after the answer, so neither the answer nor its speed shows whether an account exists.
    private final ThreadPoolExecutor worker =
            new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(100));

    public PasswordResetService(UserRepository users, PasswordResetRepository resets, LoginSessionRepository sessions,
                                PasswordEncoder passwords, AttemptLimiter limiter, ResetMail mail) {
        this.users = users;
        this.resets = resets;
        this.sessions = sessions;
        this.passwords = passwords;
        this.limiter = limiter;
        this.mail = mail;
    }

    public void request(String email) {
        if (!mail.enabled()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Emails are off");
        try {
            worker.execute(() -> sendLink(email));
        } catch (RejectedExecutionException busy) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Too many emails are waiting");
        }
    }

    private void sendLink(String email) {
        try {
            var matches = users.findAccounts(email);
            if (matches.size() != 1) return;
            var user = matches.get(0);
            limiter.use("reset emails", EMAILS_PER_DAY, Duration.ofDays(1));
            Instant now = Instant.now();
            resets.deleteExpired(now);
            byte[] bytes = new byte[32];
            random.nextBytes(bytes);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            resets.save(new PasswordReset(hash(token), user.getId(), now.plus(LIFETIME)));
            mail.send(user.getEmail(), token);
        } catch (RuntimeException ex) {
            // The message can contain the private address of the mail script.
            log.error("A password reset email was not sent: {}", ex.getClass().getSimpleName());
        }
    }

    // Returns the account's email address.
    @Transactional
    public String reset(String token, String password) {
        if (UserServiceImpl.tooLong(password)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password exceeds 72 bytes");
        }
        String hash = hash(token);
        var link = resets.findById(hash).filter(found -> found.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(PasswordResetService::invalidLink);
        // When the same link is sent twice at once, only one request deletes the row.
        if (resets.use(hash) == 0) throw invalidLink();
        var user = users.findById(link.getUserId()).orElseThrow(PasswordResetService::invalidLink);
        user.setPassword(passwords.encode(password));
        users.saveAndFlush(user);
        // Whoever knew the old password loses access everywhere.
        resets.deleteForUser(user.getId());
        sessions.deleteForUser(user.getId());
        return user.getEmail();
    }

    private static ResponseStatusException invalidLink() {
        return new ResponseStatusException(HttpStatus.GONE, "This link was used or has expired");
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    @PreDestroy
    void finishEmails() throws InterruptedException {
        worker.shutdown();
        worker.awaitTermination(10, TimeUnit.SECONDS);
    }
}
