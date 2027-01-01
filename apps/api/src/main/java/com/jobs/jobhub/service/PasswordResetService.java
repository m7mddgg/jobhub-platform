package com.jobs.jobhub.service;

import com.jobs.jobhub.model.PasswordReset;
import com.jobs.jobhub.model.SentEmail.Kind;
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

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@Service
public class PasswordResetService {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final Duration LIFETIME = Duration.ofMinutes(30);

    private final UserRepository users;
    private final PasswordResetRepository resets;
    private final LoginSessionRepository sessions;
    private final PasswordEncoder passwords;
    private final EmailQuota quota;
    private final AccountMail mail;
    // The work happens after the answer, so neither the answer nor its speed shows whether an account exists.
    private final ThreadPoolExecutor worker =
            new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(100));

    public PasswordResetService(UserRepository users, PasswordResetRepository resets, LoginSessionRepository sessions,
                                PasswordEncoder passwords, EmailQuota quota, AccountMail mail) {
        this.users = users;
        this.resets = resets;
        this.sessions = sessions;
        this.passwords = passwords;
        this.quota = quota;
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
            if (users.findAccounts(email).size() != 1) return;
            quota.use(Kind.RESET);
            sendTo(email);
        } catch (RuntimeException ex) {
            // The message can contain the private address of the mail script.
            log.error("A password reset email was not sent: {}", ex.getClass().getSimpleName());
        }
    }

    // Emails a link at once. Returns false when the address has no account.
    boolean sendTo(String email) {
        var matches = users.findAccounts(email);
        // An old database may hold one address twice. Nobody gets a link then.
        if (matches.size() != 1) return !matches.isEmpty();
        var user = matches.get(0);
        Instant now = Instant.now();
        resets.deleteExpired(now);
        String token = EmailToken.create();
        resets.save(new PasswordReset(EmailToken.hash(token), user.getId(), now.plus(LIFETIME)));
        mail.sendReset(user.getEmail(), token);
        return true;
    }

    // Returns the account's email address.
    @Transactional
    public String reset(String token, String password) {
        if (UserServiceImpl.tooLong(password)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password exceeds 72 bytes");
        }
        String hash = EmailToken.hash(token);
        var link = resets.findById(hash).filter(found -> found.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(PasswordResetService::invalidLink);
        // When the same link is sent twice at once, only one request deletes the row.
        if (resets.use(hash) == 0) throw invalidLink();
        var user = users.findById(link.getUserId()).orElseThrow(PasswordResetService::invalidLink);
        user.setPassword(passwords.encode(password));
        user.setEmailConfirmed(true);
        users.saveAndFlush(user);
        // Whoever knew the old password loses access everywhere.
        resets.deleteForUser(user.getId());
        sessions.deleteForUser(user.getId());
        return user.getEmail();
    }

    private static ResponseStatusException invalidLink() {
        return new ResponseStatusException(HttpStatus.GONE, "This link was used or has expired");
    }

    @PreDestroy
    void finishEmails() throws InterruptedException {
        worker.shutdown();
        worker.awaitTermination(10, TimeUnit.SECONDS);
    }
}
