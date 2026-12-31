package com.jobs.jobhub.Config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

// The website adds a secret key to every request. Without it, anyone could call this server directly and invent the
// visitor's address, which the sign-in limits depend on. Off when no key is set, as in local development.
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class WebsiteOnlyFilter extends OncePerRequestFilter {
    static final String HEADER = "X-JobHub-Proxy-Key";
    private final byte[] key;

    WebsiteOnlyFilter(@Value("${JOBHUB_PROXY_KEY:}") String key) {
        this.key = key.strip().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String sent = request.getHeader(HEADER);
        // The host checks this one address to see whether the server is ready.
        boolean healthCheck = "GET".equals(request.getMethod()) && "/api/auth/session".equals(request.getRequestURI());
        if (key.length == 0 || healthCheck
                || sent != null && MessageDigest.isEqual(key, sent.getBytes(StandardCharsets.UTF_8))) {
            chain.doFilter(request, response);
        } else {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        }
    }
}
