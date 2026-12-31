package com.jobs.jobhub.controller;

import com.jobs.jobhub.service.AttemptLimiter;
import com.jobs.jobhub.service.SessionService;
import com.jobs.jobhub.service.UserService;
import com.jobs.jobhub.service.UserService.Profile;
import com.jobs.jobhub.service.UserService.Registration;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserService users;
    private final SessionService sessions;
    private final AttemptLimiter limiter;
    private final boolean secure;

    public AuthController(UserService users, SessionService sessions, AttemptLimiter limiter,
                          @Value("${JOBHUB_COOKIE_SECURE:false}") boolean secure) {
        this.users = users;
        this.sessions = sessions;
        this.limiter = limiter;
        this.secure = secure;
    }

    public record Login(@NotBlank @Size(max=255) @Pattern(regexp=UserService.NO_NUL) String email, @NotBlank @Size(max=255) String password) {}
    public record Session(Profile user, Instant expiresAt, String sessionId) {}

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("token", token.getToken());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Profile register(@Valid @RequestBody Registration form, HttpServletRequest request) {
        String address = address(request);
        if (address != null) limiter.use("register " + address, 20, Duration.ofHours(1));
        limiter.use("register", 200, Duration.ofHours(1));
        return users.register(form);
    }

    @PostMapping("/login")
    public Session login(@Valid @RequestBody Login form, HttpServletRequest request, HttpServletResponse response) {
        String address = address(request);
        String email = form.email().strip().toLowerCase(Locale.ROOT);
        String visitor = "login " + address + " " + email;
        var window = Duration.ofMinutes(15);
        if (address != null) limiter.use("login " + address, 100, window);
        limiter.use(visitor, 10, window);
        // Guesses for one account from many addresses. Higher, so a stranger cannot easily lock the owner out.
        limiter.use("login " + email, 50, window);
        Profile user = users.authenticate(form.email(), form.password());
        limiter.forget(visitor);
        Jwt jwt = sessions.start(user.id());
        setCookie(request, response, jwt.getTokenValue(), SessionService.LIFETIME);
        return new Session(user, jwt.getExpiresAt(), jwt.getId());
    }

    @GetMapping("/session")
    public Session session(@AuthenticationPrincipal Jwt jwt) {
        if (jwt == null) return null;
        return new Session(users.profile(Integer.parseInt(jwt.getSubject())), jwt.getExpiresAt(), jwt.getId());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@AuthenticationPrincipal Jwt jwt, HttpServletRequest request, HttpServletResponse response) {
        sessions.logout(jwt);
        setCookie(request, response, "", Duration.ZERO);
    }

    // Vercel adds the visitor's address. Without it, count per email only, so visitors never block each other.
    private static String address(HttpServletRequest request) {
        String visitor = request.getHeader("X-Vercel-Forwarded-For");
        return visitor == null || visitor.length() > 100 ? null : visitor;
    }

    private void setCookie(HttpServletRequest request, HttpServletResponse response, String token, Duration life) {
        ResponseCookie cookie = ResponseCookie.from(SessionService.COOKIE, token)
                .httpOnly(true).sameSite("Strict").secure(secure || request.isSecure())
                .path("/api").maxAge(life).build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}

