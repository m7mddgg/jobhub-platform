package com.jobs.jobhub.service;

import com.jobs.jobhub.model.SavedJob.Source;
import com.jobs.jobhub.source.ExternalJob;
import com.jobs.jobhub.source.JobSource;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RemoteJobServiceTest {
    private final Clock clock = mock(Clock.class);
    private final Instant start = Instant.parse("2026-12-01T12:00:00Z");
    private final FakeSource freelancer = new FakeSource(Source.Freelancer, true);
    private final FakeSource jobicy = new FakeSource(Source.Jobicy, false);
    private final RemoteJobService service =
            new RemoteJobService(List.of(freelancer, jobicy), RestClient.create(), clock);

    private static class FakeSource implements JobSource {
        private final Source source;
        private final boolean keepsRecent;
        private List<ExternalJob> answer = List.of();
        private boolean down;
        private int calls;

        FakeSource(Source source, boolean keepsRecent) {
            this.source = source;
            this.keepsRecent = keepsRecent;
        }

        public Source source() { return source; }
        public Duration refreshEvery() { return Duration.ofHours(1); }
        public boolean keepsRecent() { return keepsRecent; }

        public List<ExternalJob> fetch(RestClient client) {
            calls++;
            if (down) throw new IllegalStateException("Offline");
            return answer;
        }
    }

    private ExternalJob job(Source source, long id, Instant postedAt) {
        return new ExternalJob(source, id, "Job " + id, "Client", "contract", null, null, null,
                List.of(), "https://example.org/" + id, null, postedAt);
    }

    private void at(Duration sinceStart) {
        when(clock.instant()).thenReturn(start.plus(sinceStart));
    }

    private List<Long> ids() {
        return service.getFeed().jobs().stream().map(ExternalJob::id).toList();
    }

    @Test
    void combinesSourcesNewestFirstAndReusesTheAnswer() {
        at(Duration.ZERO);
        freelancer.answer = List.of(job(Source.Freelancer, 1, start.minusSeconds(60)));
        jobicy.answer = Arrays.asList(job(Source.Jobicy, 1, start.minusSeconds(5)),
                job(Source.Jobicy, 1, start), job(Source.Jobicy, 2, null));
        var feed = service.getFeed();
        assertEquals(List.of(Source.Jobicy, Source.Freelancer, Source.Jobicy),
                feed.jobs().stream().map(ExternalJob::source).toList());
        assertFalse(feed.stale());
        assertTrue(feed.unavailable().isEmpty());
        service.getFeed();
        assertEquals(1, freelancer.calls);
        assertEquals(1, jobicy.calls);
    }

    @Test
    void keepsWorkingWhenOneSourceIsDown() {
        at(Duration.ZERO);
        freelancer.down = true;
        jobicy.answer = List.of(job(Source.Jobicy, 7, start));
        var feed = service.getFeed();
        assertEquals(1, feed.jobs().size());
        assertEquals(List.of(Source.Freelancer), feed.unavailable());
        service.getFeed();
        assertEquals(1, freelancer.calls);
        freelancer.down = false;
        freelancer.answer = List.of(job(Source.Freelancer, 8, start));
        at(Duration.ofMinutes(15));
        assertEquals(2, service.getFeed().jobs().size());
        assertEquals(1, jobicy.calls);
    }

    @Test
    void reportsOldResultsAndDropsThemAfterADay() {
        at(Duration.ZERO);
        jobicy.answer = List.of(job(Source.Jobicy, 1, start));
        assertFalse(service.getFeed().stale());
        jobicy.down = true;
        at(Duration.ofHours(2));
        assertTrue(service.getFeed().stale());
        assertEquals(List.of(1L), ids());
        at(Duration.ofDays(1));
        assertEquals(List.of(Source.Jobicy), service.getFeed().unavailable());
    }

    @Test
    void failsOnlyWhenEverySourceIsDown() {
        at(Duration.ZERO);
        freelancer.down = true;
        jobicy.down = true;
        var error = assertThrows(ResponseStatusException.class, service::getFeed);
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
    }

    @Test
    void remembersRecentProjectsOnlyForShortFeeds() {
        at(Duration.ZERO);
        freelancer.answer = List.of(job(Source.Freelancer, 1, start));
        jobicy.answer = List.of(job(Source.Jobicy, 10, start));
        assertEquals(List.of(1L, 10L), ids());
        freelancer.answer = List.of(job(Source.Freelancer, 2, start.plusSeconds(60)));
        jobicy.answer = List.of(job(Source.Jobicy, 11, start.plusSeconds(30)));
        at(Duration.ofHours(1));
        assertEquals(List.of(2L, 11L, 1L), ids());
        freelancer.answer = List.of();
        at(Duration.ofDays(1));
        assertEquals(List.of(2L, 11L), ids());
    }
}
