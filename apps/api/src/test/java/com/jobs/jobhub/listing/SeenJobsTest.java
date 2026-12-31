package com.jobs.jobhub.listing;

import com.jobs.jobhub.model.SavedJob.Source;
import com.jobs.jobhub.repository.SeenJobRepository;
import com.jobs.jobhub.source.ExternalJob;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SeenJobsTest {
    private final Instant start = Instant.parse("2026-12-01T12:00:00Z");
    private final SeenJobRepository rows = mock(SeenJobRepository.class);

    private ExternalJob job(long id, String title, Instant posted) {
        return new ExternalJob(Source.Jobicy, id, title, "Studio", "contract", null, null, null, List.of(), "https://jobicy.com/jobs/" + id, null, posted);
    }

    @Test
    void remembersTheFirstTimeAndNoticesReposts() {
        var seen = new SeenJobs(rows);
        var old = seen.mark(Source.Jobicy, List.of(job(1, "Designer", start.minus(Duration.ofDays(5)))), start).get(0);
        assertEquals(start.minus(Duration.ofDays(5)), old.firstSeen());
        Instant later = start.plus(Duration.ofDays(2));
        var next = seen.mark(Source.Jobicy, List.of(job(1, "Designer", later), job(2, "Designer", later), job(3, "Writer", start)), later);
        assertEquals(old.firstSeen(), next.get(0).firstSeen());
        assertNull(next.get(0).postedBefore());
        assertEquals(old.firstSeen(), next.get(1).postedBefore());
        // It says that it is from yesterday, but JobHub only sees it now.
        assertEquals(later, next.get(2).firstSeen());
    }

    @Test
    void continuesAfterARestartAndWithoutADatabase() {
        when(rows.findAll()).thenReturn(List.of(new SeenJob("Jobicy/1", job(1, "Designer", null).fingerprint(), start, null)));
        Instant later = start.plus(Duration.ofDays(9));
        var jobs = new SeenJobs(rows).mark(Source.Jobicy, List.of(job(1, "Designer", null), job(8, "Designer", start)), later);
        assertEquals(start, jobs.get(0).firstSeen());
        assertEquals(later, jobs.get(1).firstSeen());
        assertEquals(start, jobs.get(1).postedBefore());

        var down = mock(SeenJobRepository.class);
        when(down.findAll()).thenThrow(new IllegalStateException("Down"));
        assertNull(new SeenJobs(down).mark(Source.Jobicy, List.of(job(1, "Designer", start)), later).get(0).firstSeen());
        verify(down, never()).saveAll(any());
    }
}
