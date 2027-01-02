package com.jobs.jobhub.controller;

import com.jobs.jobhub.service.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;

// The visitor leaves for Google or LinkedIn and comes back with a one-time code. Every answer here is a redirect.
@RestController
@RequestMapping("/api/auth/social/{provider}")
public class SocialLoginController {
    private static final Logger log = LoggerFactory.getLogger(SocialLoginController.class);
    static final String COOKIE = "JOBHUB_SOCIAL";
    private static final String PATH = "/api/auth/social";

    private final SocialClient client;
    private final SocialLoginService logins;
    private final SessionService sessions;
    private final SessionCookies cookies;
    private final AttemptLimiter limiter;
    private final String web;

    public SocialLoginController(SocialClient client, SocialLoginService logins, SessionService sessions,
                                 SessionCookies cookies, AttemptLimiter limiter,
                                 @Value("${JOBHUB_WEB_ORIGIN:http://localhost:4200}") String web) {
        this.client = client;
        this.logins = logins;
        this.sessions = sessions;
        this.cookies = cookies;
        this.limiter = limiter;
        this.web = web;
    }

    @GetMapping
    public ResponseEntity<Void> start(@PathVariable SocialProvider provider,
                                      @RequestParam(name = "new", defaultValue = "false") boolean signUp,
                                      HttpServletRequest request, HttpServletResponse response) {
        if (!client.enabled(provider)) return page("/login?notice=failed");
        String state = EmailToken.create();
        String verifier = EmailToken.create();
        // Lax, because the visitor comes back from another website. It only proves that this browser started here.
        cookies.add(request, response, COOKIE, provider + "." + state + "." + verifier + "." + signUp,
                "Lax", PATH, Duration.ofMinutes(10));
        return redirect(client.signInAddress(provider, state, verifier));
    }

    @GetMapping("/callback")
    public ResponseEntity<Void> finish(@PathVariable SocialProvider provider,
                                       @RequestParam(defaultValue = "") String code,
                                       @RequestParam(defaultValue = "") String state,
                                       @RequestParam(defaultValue = "") String error,
                                       @CookieValue(name = COOKIE, defaultValue = "") String started,
                                       HttpServletRequest request, HttpServletResponse response) {
        cookies.add(request, response, COOKIE, "", "Lax", PATH, Duration.ZERO);
        String[] parts = started.split("\\.");
        // Without this check, a stranger could sign a visitor in to the stranger's account.
        if (parts.length != 4 || state.isEmpty() || !parts[0].equals(provider.name()) || !same(parts[1], state)) {
            return page("/login?notice=failed");
        }
        if (!error.isEmpty()) return page("/login?notice=cancelled");
        if (code.isEmpty() || code.length() > 2000 || !client.enabled(provider)) return page("/login?notice=failed");
        try {
            String address = SessionCookies.address(request);
            if (address != null) limiter.use("social " + address, 30, Duration.ofMinutes(15));
            var person = client.person(provider, code, parts[2]);
            // Counts real accounts only, so made-up codes cannot stop everyone else from signing in.
            limiter.use("social", 300, Duration.ofHours(1));
            var member = logins.signIn(provider, person, Boolean.parseBoolean(parts[3]));
            if (member.isEmpty()) return page("/login?notice=email");
            if (member.get() == SocialLoginService.Member.UNKNOWN) return page("/register?notice=unknown");
            cookies.signIn(request, response, sessions.start(member.get().userId()));
            return page(member.get().created() ? "/profile?welcome=" + provider : "/jobs");
        } catch (ResponseStatusException busy) {
            return page("/login?notice=busy");
        } catch (RuntimeException ex) {
            // The message can contain the one-time code.
            log.error("Sign-in with {} failed: {}", provider, ex.getClass().getSimpleName());
            return page("/login?notice=failed");
        }
    }

    private static boolean same(String expected, String actual) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }

    private ResponseEntity<Void> page(String path) {
        return redirect(web + path);
    }

    private static ResponseEntity<Void> redirect(String address) {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(address)).build();
    }
}
