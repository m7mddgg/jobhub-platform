package com.jobs.jobhub.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class RemoteJobServiceTest {
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final Clock clock = mock(Clock.class);
    private final RemoteJobService service = new RemoteJobService(builder.build(), clock);
    private final Instant start = Instant.parse("2026-12-01T12:00:00Z");
    private static final String DATA = """
            {"jobs":[
              {"id":1,"title":"Engineer","company_name":"ABC","url":"https://remotive.com/remote-jobs/dev/1",
               "tags":[" Java ", "Java", null],"job_type":"full_time","description":"<div>HTML</div>"},
              {"id":1,"title":"Duplicate","company_name":"ABC","url":"https://remotive.com/remote-jobs/dev/1"},
              {"id":2,"title":"Bad host","company_name":"ABC","url":"https://remotive.com.example.org/remote-jobs/2"},
              {"id":3,"title":"Wrong scheme","company_name":"ABC","url":"http://remotive.com/remote-jobs/3"},
              {"id":4,"title":"Missing URL","company_name":"ABC"}
            ]}
            """;

    @Test
    void filtersLinksDeduplicatesAndCachesListings() {
        when(clock.instant()).thenReturn(start);
        server.expect(requestTo(RemoteJobService.URL)).andRespond(withSuccess(DATA, MediaType.APPLICATION_JSON));
        var feed = service.getFeed();
        assertEquals(1, feed.jobs().size());
        assertEquals("ABC", feed.jobs().get(0).company());
        assertEquals(List.of("Java"), feed.jobs().get(0).tags());
        assertFalse(feed.stale());
        assertSame(feed, service.getFeed());
        server.verify();
    }

    @Test
    void reportsStaleResultsAndExpiresThemAfterADay() {
        when(clock.instant()).thenReturn(start, start.plus(6, ChronoUnit.HOURS), start.plus(1, ChronoUnit.DAYS));
        server.expect(requestTo(RemoteJobService.URL)).andRespond(withSuccess(DATA, MediaType.APPLICATION_JSON));
        server.expect(requestTo(RemoteJobService.URL)).andRespond(withServerError());
        server.expect(requestTo(RemoteJobService.URL)).andRespond(withServerError());
        assertFalse(service.getFeed().stale());
        assertTrue(service.getFeed().stale());
        assertThrows(ResponseStatusException.class, service::getFeed);
        server.verify();
    }

    @Test
    void backsOffAfterProviderFailure() {
        when(clock.instant()).thenReturn(start);
        server.expect(requestTo(RemoteJobService.URL)).andRespond(withServerError());
        for (int i = 0; i < 2; i++) {
            var error = assertThrows(ResponseStatusException.class, service::getFeed);
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
        }
        server.verify();
    }
}
