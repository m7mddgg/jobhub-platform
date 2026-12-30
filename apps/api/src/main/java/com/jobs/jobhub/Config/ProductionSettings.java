package com.jobs.jobhub.Config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

import java.net.URI;
import java.util.Locale;

@Configuration(proxyBeanMethods = false)
@Profile("prod")
public class ProductionSettings {
    public ProductionSettings(Environment env) {
        require(env, "JOBHUB_JWT_SECRET");
        require(env, "JOBHUB_DB_USER");
        require(env, "JOBHUB_DB_PASSWORD");
        if (!"true".equalsIgnoreCase(env.getProperty("JOBHUB_COOKIE_SECURE"))) {
            throw new IllegalStateException("Enable secure cookies in production");
        }
        String web = require(env, "JOBHUB_WEB_ORIGIN");
        URI origin = URI.create(web);
        if (!"https".equals(origin.getScheme()) || origin.getHost() == null
                || origin.getHost().endsWith(".invalid") || origin.getHost().equalsIgnoreCase("localhost")
                || origin.getUserInfo() != null || !web.equals("https://" + origin.getRawAuthority())) {
            throw new IllegalStateException("Set a single HTTPS web origin without a path");
        }
        String dbUrl = require(env, "JOBHUB_DB_URL");
        if (env.matchesProfiles("neon")) {
            if (!dbUrl.matches("jdbc:postgresql://[a-z0-9.-]+[.]neon[.]tech(:5432)?/[A-Za-z0-9_-]+"
                    + "[?]sslmode=verify-full&sslfactory=org[.]postgresql[.]ssl[.]DefaultJavaSSLFactory")) {
                throw new IllegalStateException("Set a Neon JDBC URL with verified TLS and separate credentials");
            }
            return;
        }
        String jdbc = dbUrl.toLowerCase(Locale.ROOT) + ";";
        if (!jdbc.startsWith("jdbc:sqlserver://") || !jdbc.contains(";encrypt=true;")
                || !jdbc.contains(";trustservercertificate=false;")
                || jdbc.contains("trustservercertificate=true") || jdbc.contains("encrypt=false")
                || jdbc.contains(".invalid:") || jdbc.contains("integratedsecurity=true")) {
            throw new IllegalStateException("Provide an encrypted SQL Server URL with certificate verification");
        }
    }

    private static String require(Environment env, String name) {
        String value = env.getProperty(name);
        if (value == null || value.isBlank()) throw new IllegalStateException("Missing " + name);
        return value;
    }
}
