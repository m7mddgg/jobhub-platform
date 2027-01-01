package com.jobs.jobhub.service;

import com.jobs.jobhub.listing.JobReports.Summary;
import com.jobs.jobhub.listing.SourceCopies;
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
    void combinesSourcesAndReusesTheAnswer() {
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
        assertEquals(List.of(10L, 1L), ids());
        freelancer.answer = List.of(job(Source.Freelancer, 2, start.plusSeconds(60)));
        jobicy.answer = List.of(job(Source.Jobicy, 11, start.plusSeconds(30)));
        at(Duration.ofHours(1));
        assertEquals(List.of(11L, 2L, 1L), ids());
        freelancer.answer = List.of();
        at(Duration.ofDays(1));
        assertEquals(List.of(11L, 2L), ids());
    }

    @Test
    void alternatesWebsitesWithFreelancerLastInEachRound() {
        at(Duration.ZERO);
        freelancer.answer = List.of(job(Source.Freelancer, 1, start), job(Source.Freelancer, 2, start.minusSeconds(1)),
                job(Source.Freelancer, 3, start.minusSeconds(2)));
        jobicy.answer = List.of(job(Source.Jobicy, 11, start.minusSeconds(900)), job(Source.Jobicy, 12, start.minusSeconds(800)));
        assertEquals(List.of(12L, 1L, 11L, 2L, 3L), ids());
    }

    @Test
    void alternatesAiTrainingPlatforms() {
        at(Duration.ZERO);
        var ai = new FakeSource(Source.AiTrainer, false);
        ai.answer = List.of(role(1, "micro1", 1), role(2, "micro1", 2), role(3, "Mercor", 3), role(4, "micro1", 4));
        var feed = new RemoteJobService(List.of(ai), RestClient.create(), clock).getFeed();
        assertEquals(List.of(1L, 3L, 2L, 4L), feed.jobs().stream().map(ExternalJob::id).toList());
    }

    private ExternalJob role(long id, String platform, int minutesAgo) {
        return new ExternalJob(Source.AiTrainer, id, "Role " + id, platform, "hourly", null, null, null,
                List.of(), "https://example.org/" + id, null, start.minus(Duration.ofMinutes(minutesAgo)));
    }

    @Test
    void removesListingsThatClosedOrGotTooOld() {
        at(Duration.ZERO);
        jobicy.answer = List.of(job(Source.Jobicy, 1, start), job(Source.Jobicy, 2, start.minus(Duration.ofDays(5))),
                job(Source.Jobicy, 3, start.minus(Duration.ofDays(61))));
        assertEquals(List.of(1L, 2L), ids());
        jobicy.answer = List.of(job(Source.Jobicy, 4, start), job(Source.Jobicy, 2, start.minus(Duration.ofDays(5))));
        at(Duration.ofHours(1));
        assertEquals(List.of(4L, 2L), ids());
    }

    @Test
    void showsTheSavedCopyAtOnceAndReadsTheWebsitesInTheBackground() {
        var saved = new java.util.EnumMap<Source, SourceCopies.Copy>(Source.class);
        saved.put(Source.Freelancer, new SourceCopies.Copy(List.of(job(Source.Freelancer, 1, start)), start));
        saved.put(Source.Jobicy, new SourceCopies.Copy(List.of(job(Source.Jobicy, 9, start)), start));
        var copies = new RemoteJobService.Copies() {
            public java.util.Map<Source, SourceCopies.Copy> read() { return saved; }
            public void save(Source source, List<ExternalJob> jobs, Instant time) { saved.put(source, new SourceCopies.Copy(jobs, time)); }
        };
        var later = new java.util.ArrayDeque<Runnable>();
        var restarted = new RemoteJobService(List.of(freelancer, jobicy), RestClient.create(), clock,
                (source, jobs, now) -> jobs, () -> Summary.EMPTY, copies, later::add);
        freelancer.answer = List.of(job(Source.Freelancer, 2, start.plusSeconds(60)));
        jobicy.down = true;

        // A recent copy is as good as a new answer, so the websites are not asked again after a restart.
        at(Duration.ofMinutes(30));
        assertEquals(start.plus(Duration.ofMinutes(30)), restarted.getFeed().fetchedAt());
        assertEquals(0, later.size());

        at(Duration.ofHours(2));
        var old = restarted.getFeed();
        assertEquals(List.of(9L, 1L), old.jobs().stream().map(ExternalJob::id).toList());
        assertEquals(start, old.fetchedAt(), "The page must be able to tell that this copy is old");
        restarted.getFeed();
        assertEquals(2, later.size(), "Visitors share one request to each website");
        while (!later.isEmpty()) later.remove().run();
        var fresh = restarted.getFeed();
        assertEquals(start.plus(Duration.ofHours(2)), fresh.fetchedAt());
        assertEquals(List.of(9L, 2L, 1L), fresh.jobs().stream().map(ExternalJob::id).toList());
        assertTrue(fresh.stale(), "Jobicy is down, so its last copy stays");
        assertEquals(2, saved.get(Source.Freelancer).jobs().size());
        assertEquals(start, saved.get(Source.Jobicy).fetchedAt());
    }
}
