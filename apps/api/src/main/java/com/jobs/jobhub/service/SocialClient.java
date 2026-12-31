package com.jobs.jobhub.service;

import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;

// Talks to Google and LinkedIn. The access token is used once and never stored.
@Component
public class SocialClient {
    public record Person(String id, String email, boolean emailConfirmed, String firstName, String lastName) {}

    private final Environment env;
    private final RestClient client;

    public SocialClient(Environment env) {
        this.env = env;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.client = RestClient.builder().requestFactory(factory).build();
    }

    public boolean enabled(SocialProvider provider) {
        return !setting(provider, "ID").isEmpty() && !setting(provider, "SECRET").isEmpty();
    }

    // For example JOBHUB_GOOGLE_ID and JOBHUB_GOOGLE_SECRET.
    private String setting(SocialProvider provider, String name) {
        return env.getProperty("JOBHUB_" + provider.name().toUpperCase(Locale.ROOT) + "_" + name, "").strip();
    }

    // The provider sends the visitor back here. It has to match the address registered with it exactly.
    private String returnAddress(SocialProvider provider) {
        return env.getProperty("JOBHUB_WEB_ORIGIN", "http://localhost:4200")
                + "/api/auth/social/" + provider.name() + "/callback";
    }

    public String signInAddress(SocialProvider provider, String state, String verifier) {
        var address = UriComponentsBuilder.fromUriString(provider.authorizeUrl)
                .queryParam("response_type", "code")
                .queryParam("client_id", "{client}")
                .queryParam("redirect_uri", "{back}")
                .queryParam("scope", "{scope}")
                .queryParam("state", state);
        if (provider.proofKey) {
            address.queryParam("code_challenge", challenge(verifier)).queryParam("code_challenge_method", "S256")
                    .queryParam("prompt", "select_account");
        }
        return address.encode().buildAndExpand(setting(provider, "ID"), returnAddress(provider),
                "openid profile email").toUriString();
    }

    public Person person(SocialProvider provider, String code, String verifier) {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        form.add("redirect_uri", returnAddress(provider));
        form.add("client_id", setting(provider, "ID"));
        form.add("client_secret", setting(provider, "SECRET"));
        if (provider.proofKey) form.add("code_verifier", verifier);
        var token = client.post().uri(provider.tokenUrl).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .accept(MediaType.APPLICATION_JSON).body(form).retrieve().body(JsonNode.class);
        String access = text(token, "access_token");
        if (access.isEmpty()) throw new IllegalStateException("No access token");

        var person = client.get().uri(provider.userInfoUrl).header("Authorization", "Bearer " + access)
                .accept(MediaType.APPLICATION_JSON).retrieve().body(JsonNode.class);
        String id = text(person, "sub");
        if (id.isEmpty() || id.length() > 255) throw new IllegalStateException("No account ID");
        return new Person(id, text(person, "email"), "true".equals(text(person, "email_verified")),
                text(person, "given_name"), text(person, "family_name"));
    }

    private static String text(JsonNode json, String field) {
        var value = json == null ? null : json.get(field);
        return value == null || value.isNull() ? "" : value.asString("").strip();
    }

    private static String challenge(String verifier) {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256")
                    .digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
