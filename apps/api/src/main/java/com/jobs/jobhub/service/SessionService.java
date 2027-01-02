package com.jobs.jobhub.service;

import com.jobs.jobhub.Config.JwtConfig;
import com.jobs.jobhub.enums.Role;
import com.jobs.jobhub.model.LoginSession;
import com.jobs.jobhub.repository.LoginSessionRepository;
import com.jobs.jobhub.repository.UserRepository;
import com.jobs.jobhub.service.UserService.Checked;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class SessionService {
    public static final Duration LIFETIME = Duration.ofHours(1);
    public static final String COOKIE = "JOBHUB_SESSION";
    public static final String CSRF_COOKIE = "JOBHUB_CSRF";
    private final LoginSessionRepository sessions;
    private final UserRepository users;
    private final JwtEncoder encoder;

    public SessionService(LoginSessionRepository sessions, UserRepository users, JwtEncoder encoder) {
        this.sessions = sessions;
        this.users = users;
        this.encoder = encoder;
    }

    // The password may have changed while it was being checked. A change that comes later waits for the lock and
    // then ends this session too.
    @Transactional
    public Jwt start(Checked login) {
        users.lock(login.user().id()).filter(user -> user.getPassword().equals(login.passwordHash()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        return start(login.user().id());
    }

    @Transactional
    public Jwt start(int userId) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant expiry = now.plus(LIFETIME);
        String id = UUID.randomUUID().toString();
        sessions.deleteExpired(now);
        sessions.save(new LoginSession(id, userId, expiry));
        var claims = JwtClaimsSet.builder().id(id).subject(Integer.toString(userId))
                .issuer(JwtConfig.ISSUER).audience(List.of(JwtConfig.AUDIENCE))
                .issuedAt(now).expiresAt(expiry).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims));
    }

    // JWT validation runs first. Resolve the current role and reject revoked sessions on every request.
    public JwtAuthenticationToken authentication(Jwt jwt) {
        if (jwt.getId() == null || jwt.getSubject() == null) throw invalidSession();
        int userId;
        try {
            userId = Integer.parseInt(jwt.getSubject());
        } catch (NumberFormatException ex) {
            throw invalidSession();
        }
        var user = sessions.currentAccount(jwt.getId(), userId, Instant.now()).orElseThrow(this::invalidSession);
        var authority = new SimpleGrantedAuthority(user.getRole() == Role.ADMIN ? "ROLE_ADMIN" : "ROLE_USER");
        return new JwtAuthenticationToken(jwt, List.of(authority));
    }

    private InvalidBearerTokenException invalidSession() {
        return new InvalidBearerTokenException("Session is no longer valid");
    }

    public void logout(Jwt jwt) {
        sessions.deleteById(jwt.getId());
    }
}
