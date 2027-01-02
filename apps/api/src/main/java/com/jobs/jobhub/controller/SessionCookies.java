package com.jobs.jobhub.controller;

import com.jobs.jobhub.service.SessionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class SessionCookies {
    private final boolean secure;

    public SessionCookies(@Value("${JOBHUB_COOKIE_SECURE:false}") boolean secure) {
        this.secure = secure;
    }

    void signIn(HttpServletRequest request, HttpServletResponse response, Jwt jwt) {
        add(request, response, SessionService.COOKIE, jwt.getTokenValue(), "Strict", "/api", SessionService.LIFETIME);
        // A write token from before the sign-in must not work after it.
        add(request, response, SessionService.CSRF_COOKIE, "", "Strict", "/api", Duration.ZERO);
    }

    void signOut(HttpServletRequest request, HttpServletResponse response) {
        add(request, response, SessionService.COOKIE, "", "Strict", "/api", Duration.ZERO);
    }

    void add(HttpServletRequest request, HttpServletResponse response, String name, String value,
             String sameSite, String path, Duration life) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(name, value)
                .httpOnly(true).sameSite(sameSite).secure(secure || request.isSecure())
                .path(path).maxAge(life).build().toString());
    }

    // Vercel adds the visitor's address. Without it, count per email only, so visitors never block each other.
    static String address(HttpServletRequest request) {
        String visitor = request.getHeader("X-Vercel-Forwarded-For");
        return visitor == null || visitor.length() > 100 ? null : visitor;
    }
}
