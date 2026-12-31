package com.jobs.jobhub.service;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.*;

class SocialClientTest {
    private final SocialClient client = new SocialClient(new MockEnvironment()
            .withProperty("JOBHUB_WEB_ORIGIN", "https://web.example.org")
            .withProperty("JOBHUB_GOOGLE_ID", "id&1").withProperty("JOBHUB_GOOGLE_SECRET", "hidden-value")
            .withProperty("JOBHUB_LINKEDIN_ID", "only-an-id"));

    @Test
    void needsBothSettingsAndNeverPutsTheSecretInTheAddress() {
        assertTrue(client.enabled(SocialProvider.google));
        assertFalse(client.enabled(SocialProvider.linkedin));
        String address = client.signInAddress(SocialProvider.google, "state", "verifier");
        assertTrue(address.startsWith("https://accounts.google.com/o/oauth2/v2/auth?response_type=code&client_id=id%261&"));
        assertTrue(address.contains("redirect_uri=https%3A%2F%2Fweb.example.org%2Fapi%2Fauth%2Fsocial%2Fgoogle%2Fcallback"));
        assertTrue(address.contains("scope=openid%20profile%20email") && address.contains("state=state"));
        assertTrue(address.contains("code_challenge_method=S256"));
        assertFalse(address.contains("hidden-value") || address.contains("verifier"));
    }
}
