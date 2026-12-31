package com.jobs.jobhub;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfSystemProperty(named = "jobhub.live", matches = "true")
class RemoteFeedLiveTest {
    @LocalServerPort int port;

    @Test
    void allowsGuestsToReadOnlyTheExternalFeed() throws Exception {
        var client = HttpClient.newHttpClient();
        String base = "http://localhost:" + port + "/api/jobs";
        var local = client.send(HttpRequest.newBuilder(URI.create(base)).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(401, local.statusCode());
        var feed = client.send(HttpRequest.newBuilder(URI.create(base + "/external")).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, feed.statusCode());
        assertTrue(feed.body().contains("\"jobs\""));
        assertTrue(feed.body().contains("https://www.freelancer.com/projects/"));
        assertTrue(feed.body().contains("https://jobicy.com/jobs/"));
    }
}
