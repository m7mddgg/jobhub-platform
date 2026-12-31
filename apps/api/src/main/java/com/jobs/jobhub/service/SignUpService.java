package com.jobs.jobhub.service;

import com.jobs.jobhub.model.PendingAccount;
import com.jobs.jobhub.repository.PendingAccountRepository;
import com.jobs.jobhub.service.UserService.NewAccount;
import com.jobs.jobhub.service.UserService.Profile;
import com.jobs.jobhub.service.UserService.ProfileUpdate;
import com.jobs.jobhub.service.UserService.Registration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;

@Service
public class SignUpService {
    private static final Logger log = LoggerFactory.getLogger(SignUpService.class);
    private static final Duration LIFETIME = Duration.ofHours(24);
    // Together with the password resets this stays below the 100 emails a day of a personal Gmail account.
    private static final int EMAILS_PER_DAY = 50;

    private final UserService users;
    private final PendingAccountRepository pending;
    private final AccountMail mail;
    private final AttemptLimiter limiter;
    private final PasswordEncoder passwords;
    private final ObjectMapper json;

    public SignUpService(UserService users, PendingAccountRepository pending, AccountMail mail,
                         AttemptLimiter limiter, PasswordEncoder passwords, ObjectMapper json) {
        this.users = users;
        this.pending = pending;
        this.mail = mail;
        this.limiter = limiter;
        this.passwords = passwords;
        this.json = json;
    }

    // Returns true when the visitor has to open an emailed link before the account exists.
    public boolean start(Registration form) {
        NewAccount account = users.prepare(form);
        if (!mail.enabled()) {
            // Without an email script, as in local development, accounts work at once.
            users.create(account, false);
            return false;
        }
        limiter.use("confirm " + account.email(), 3, Duration.ofHours(1));
        limiter.use("sign-up emails", EMAILS_PER_DAY, Duration.ofDays(1));
        Instant now = Instant.now();
        pending.deleteExpired(now);
        String token = EmailToken.create();
        String hash = EmailToken.hash(token);
        pending.save(new PendingAccount(hash, account.email(), account.passwordHash(),
                json.writeValueAsString(account.details()), now.plus(LIFETIME)));
        try {
            mail.sendConfirmation(account.email(), token);
        } catch (RuntimeException ex) {
            // The message can contain the private address of the mail script.
            log.error("A sign-up email was not sent: {}", ex.getClass().getSimpleName());
            pending.deleteById(hash);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The email was not sent");
        }
        return true;
    }

    // Several links can wait for one address. The first one opened decides, and the others stop working.
    // The password proves that the owner of the mailbox is also the person who signed up. Without it, a stranger
    // could sign up with someone's address, wait for the click and share the account.
    public Profile confirm(String token, String password) {
        String hash = EmailToken.hash(token);
        var account = pending.findById(hash)
                .filter(found -> found.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(SignUpService::invalidLink);
        limiter.use("open " + hash, 10, LIFETIME);
        if (UserServiceImpl.tooLong(password) || !passwords.matches(password, account.getPassword())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong password");
        }
        Profile user;
        try {
            user = users.create(new NewAccount(account.getEmail(), account.getPassword(),
                    json.readValue(account.getDetails(), ProfileUpdate.class)), true);
        } catch (ResponseStatusException registered) {
            throw invalidLink();
        }
        pending.deleteForEmail(account.getEmail());
        return user;
    }

    private static ResponseStatusException invalidLink() {
        return new ResponseStatusException(HttpStatus.GONE, "This link was used or has expired");
    }
}
