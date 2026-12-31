package com.jobs.jobhub.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

// Sends through a small Google Apps Script (apps/mail/reset-email.gs), because Railway blocks SMTP on free plans.
@Component
public class ResetMail {
    private static final Logger log = LoggerFactory.getLogger(ResetMail.class);

    // Anyone who knows this address can send reset emails, so never log it.
    private final String url;
    private final RestClient client;

    public ResetMail(@Value("${JOBHUB_MAIL_URL:}") String url) {
        this.url = url.strip();
        // The script runs first and then answers with a redirect to its result.
        var http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(5)).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(40));
        this.client = RestClient.builder().requestFactory(factory).build();
        if (enabled()) log.info("Password reset emails are on");
        else if (this.url.isEmpty()) log.info("Password reset emails are off");
        else log.warn("Password reset emails are off: JOBHUB_MAIL_URL is not an Apps Script web app address");
    }

    public boolean enabled() {
        return url.matches("https://script\\.google\\.com/(a/)?macros/([A-Za-z0-9.-]+/)?s/[A-Za-z0-9_-]+/exec");
    }

    public void send(String email, String token) {
        String answer = client.post().uri(url).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("to", email, "token", token)).retrieve().body(String.class);
        if (!"sent".equals(answer)) throw new IllegalStateException("The mail script did not send the message");
    }
}
