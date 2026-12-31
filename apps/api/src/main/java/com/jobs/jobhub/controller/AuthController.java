package com.jobs.jobhub.controller;

import com.jobs.jobhub.service.AttemptLimiter;
import com.jobs.jobhub.service.PasswordResetService;
import com.jobs.jobhub.service.SessionService;
import com.jobs.jobhub.service.SignUpService;
import com.jobs.jobhub.service.UserService;
import com.jobs.jobhub.service.UserService.Profile;
import com.jobs.jobhub.service.UserService.Registration;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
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
    private final SignUpService signUps;
    private final SessionService sessions;
    private final PasswordResetService resets;
    private final AttemptLimiter limiter;
    private final SessionCookies cookies;

    public AuthController(UserService users, SignUpService signUps, SessionService sessions,
                          PasswordResetService resets, AttemptLimiter limiter, SessionCookies cookies) {
        this.users = users;
        this.signUps = signUps;
        this.sessions = sessions;
        this.resets = resets;
        this.limiter = limiter;
        this.cookies = cookies;
    }

    public record Login(@NotBlank @Size(max=255) @Pattern(regexp=UserService.NO_NUL) String email, @NotBlank @Size(max=255) String password) {}
    public record Confirmation(@NotBlank @Size(max=100) String token, @NotBlank @Size(max=255) String password) {}
    public record ForgotPassword(@NotBlank @Email @Size(max=255) @Pattern(regexp=UserService.NO_NUL) String email) {}
    public record NewPassword(@NotBlank @Size(max=100) String token, @NotBlank @Size(min=8, max=72) String password) {}
    public record Session(Profile user, Instant expiresAt, String sessionId) {}

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("token", token.getToken());
    }

    @PostMapping("/register")
    public ResponseEntity<Void> register(@Valid @RequestBody Registration form, HttpServletRequest request) {
        String address = SessionCookies.address(request);
        if (address != null) limiter.use("register " + address, 10, Duration.ofHours(1));
        limiter.use("register", 200, Duration.ofHours(1));
        // 201: the account is ready. 202: it is created when the visitor opens the emailed link.
        return ResponseEntity.status(signUps.start(form) ? HttpStatus.ACCEPTED : HttpStatus.CREATED).build();
    }

    @PostMapping("/confirm-email")
    public Session confirmEmail(@Valid @RequestBody Confirmation form, HttpServletRequest request,
                                HttpServletResponse response) {
        Profile user = signUps.confirm(form.token(), form.password());
        return signedIn(user, sessions.start(user.id()), request, response);
    }

    @PostMapping("/login")
    public Session login(@Valid @RequestBody Login form, HttpServletRequest request, HttpServletResponse response) {
        String address = SessionCookies.address(request);
        String email = normalize(form.email());
        String visitor = visitor(address, email);
        var window = Duration.ofMinutes(15);
        if (address != null) limiter.use("login " + address, 100, window);
        limiter.use(visitor, 10, window);
        // Guesses for one account from many addresses. Higher, so a stranger cannot easily lock the owner out.
        limiter.use("login " + email, 50, window);
        var login = users.authenticate(form.email(), form.password());
        Jwt jwt = sessions.start(login);
        limiter.forget(visitor);
        return signedIn(login.user(), jwt, request, response);
    }

    private Session signedIn(Profile user, Jwt jwt, HttpServletRequest request, HttpServletResponse response) {
        cookies.signIn(request, response, jwt);
        return new Session(user, jwt.getExpiresAt(), jwt.getId());
    }

    // The answer is the same with and without an account, so nobody can use it to check who is registered.
    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void forgotPassword(@Valid @RequestBody ForgotPassword form, HttpServletRequest request) {
        String address = SessionCookies.address(request);
        String email = normalize(form.email());
        var window = Duration.ofHours(1);
        if (address != null) limiter.use("forgot " + address, 10, window);
        limiter.use("forgot " + email, 3, window);
        resets.request(email);
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody NewPassword form, HttpServletRequest request,
                              HttpServletResponse response) {
        String email = normalize(resets.reset(form.token(), form.password()));
        // Wrong guesses before the reset must not block the first sign-in after it.
        limiter.forget(visitor(SessionCookies.address(request), email));
        limiter.forget("login " + email);
        cookies.signOut(request, response);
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
        cookies.signOut(request, response);
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static String visitor(String address, String email) {
        return "login " + address + " " + email;
    }
}
