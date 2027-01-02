package com.jobs.jobhub.Config;

import com.jobs.jobhub.service.SessionService;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.Filter;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.util.WebUtils;

import java.util.List;
import java.util.Set;

@Configuration
public class SecurityConfig {
    private static final Set<String> PUBLIC = Set.of("/api/auth/register", "/api/auth/login",
            "/api/auth/forgot-password", "/api/auth/reset-password", "/api/auth/confirm-email",
            "/api/auth/csrf", "/api/jobs/external");

    @Bean
    PasswordEncoder passwordEncoder() {
        return new LimitedPasswordEncoder(new BCryptPasswordEncoder(12));
    }

    private BearerTokenAuthenticationToken fromCookie(HttpServletRequest request) {
        String path = request.getServletPath();
        if (PUBLIC.contains(path) || path.startsWith("/api/auth/social/") || path.startsWith("/api/jobs/external/")) return null;
        Cookie cookie = WebUtils.getCookie(request, SessionService.COOKIE);
        if (cookie == null || cookie.getValue().isBlank()) return null;
        return new BearerTokenAuthenticationToken(cookie.getValue());
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtDecoder decoder, SessionService sessions,
                                            @Value("${JOBHUB_COOKIE_SECURE:false}") boolean secure) {
        var provider = new JwtAuthenticationProvider(decoder);
        provider.setJwtAuthenticationConverter(sessions::authentication);
        var unauthorized = new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED);
        // Keep Spring CSRF checks for every write, including requests authenticated by the JWT cookie.
        var authFilter = new BearerTokenAuthenticationFilter(new ProviderManager(provider), this::fromCookie);
        authFilter.setAuthenticationEntryPoint(unauthorized);

        // Block stale tabs from sending a request under a different browser session.
        Filter sessionCheck = (request, response, chain) -> {
            String expected = ((HttpServletRequest) request).getHeader("X-JobHub-Session");
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            if (expected != null && authentication != null && authentication.getPrincipal() instanceof Jwt jwt
                    && !expected.equals(jwt.getId())) {
                ((jakarta.servlet.http.HttpServletResponse) response).setStatus(401);
                return;
            }
            chain.doFilter(request, response);
        };

        var csrfCookies = new CookieCsrfTokenRepository();
        csrfCookies.setCookieName(SessionService.CSRF_COOKIE);
        csrfCookies.setCookieCustomizer(cookie -> {
            cookie.path("/api").sameSite("Strict").httpOnly(true);
            if (secure) cookie.secure(true);
        });

        return http.cors(Customizer.withDefaults())
                // Every request signs in again with its cookie. Spring would drop the token each time and break a write
                // that another tab or request is about to send. SessionCookies drops it at the real sign-in.
                .csrf(csrf -> csrf.csrfTokenRepository(csrfCookies)
                        .sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .logout(logout -> logout.disable())
                .exceptionHandling(errors -> errors.authenticationEntryPoint(unauthorized))
                .addFilter(authFilter)
                .addFilterAfter(sessionCheck, BearerTokenAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/csrf", "/api/jobs/external", "/api/auth/session",
                                "/api/auth/social/*", "/api/auth/social/*/callback", "/api/jobs/external/*/*").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login",
                                "/api/auth/forgot-password", "/api/auth/reset-password",
                                "/api/auth/confirm-email", "/api/assistant", "/api/jobs/external/*/*/reports").permitAll()
                        .requestMatchers("/api/auth/logout", "/api/users/me", "/api/users/me/cv")
                            .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/jobs", "/api/applications/me", "/api/applications/me/page")
                            .authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/saved-jobs").authenticated()
                        .requestMatchers("/api/saved-searches", "/api/saved-searches/*", "/api/saved-searches/*/seen").authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/saved-jobs/*/*").authenticated()
                        .requestMatchers(HttpMethod.DELETE, "/api/saved-jobs/*/*").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/applications").hasRole("USER")
                        .requestMatchers(HttpMethod.GET, "/api/applications/job/*").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/applications/*").hasRole("ADMIN")
                        .requestMatchers("/api/jobs/**", "/api/admin/**").hasRole("ADMIN")
                        .anyRequest().denyAll())
                .build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${JOBHUB_WEB_ORIGIN:http://localhost:4200}") String origin) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(origin));
        config.setAllowCredentials(true);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Content-Type", "X-XSRF-TOKEN", "X-JobHub-Session"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}

