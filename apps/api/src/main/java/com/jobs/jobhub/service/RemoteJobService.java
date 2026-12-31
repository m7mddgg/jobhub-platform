package com.jobs.jobhub.service;

import com.jobs.jobhub.model.SavedJob.Source;
import com.jobs.jobhub.source.ExternalJob;
import com.jobs.jobhub.source.JobSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.CompletableFuture;

@Service
public class RemoteJobService {
    private static final Logger log = LoggerFactory.getLogger(RemoteJobService.class);
    private static final Duration MAX_AGE = Duration.ofDays(1);
    private static final int MAX_PER_SOURCE = 200;

    private final RestClient client;
    private final Clock clock;
    private final List<CachedSource> sources;

    public record Feed(List<ExternalJob> jobs, Instant fetchedAt, boolean stale, List<Source> unavailable) {}

    @Autowired
    public RemoteJobService(List<JobSource> sources) {
        this(sources, defaultClient(), Clock.systemUTC());
    }

    RemoteJobService(List<JobSource> sources, RestClient client, Clock clock) {
        this.client = client;
        this.clock = clock;
        this.sources = sources.stream().map(CachedSource::new).toList();
    }

    private static RestClient defaultClient() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(8));
        return RestClient.builder().requestFactory(factory)
                .defaultHeader(HttpHeaders.USER_AGENT, "JobHub/1.0 (+https://github.com/m7mddgg/jobhub-platform)")
                .build();
    }

    // Ask all websites at the same time. One that is down does not hide the others.
    public Feed getFeed() {
        Instant now = clock.instant();
        sources.stream().map(source -> CompletableFuture.runAsync(() -> source.refresh(now)))
                .toList().forEach(CompletableFuture::join);

        var jobs = new ArrayList<ExternalJob>();
        var unavailable = new ArrayList<Source>();
        boolean stale = false;
        for (var source : sources) {
            if (!source.usable(now)) {
                unavailable.add(source.origin.source());
                continue;
            }
            jobs.addAll(source.jobs);
            stale |= source.failed;
        }
        if (unavailable.size() == sources.size()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "All job sources are unavailable");
        }
        jobs.sort(Comparator.comparing(ExternalJob::postedAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return new Feed(jobs, now, stale, unavailable);
    }

    private class CachedSource {
        private final JobSource origin;
        private volatile List<ExternalJob> jobs = List.of();
        private volatile Instant fetchedAt;
        private volatile boolean failed;
        private Instant nextFetch = Instant.MIN;

        CachedSource(JobSource origin) {
            this.origin = origin;
        }

        // Visitors arriving together share one request to the website.
        synchronized void refresh(Instant now) {
            if (now.isBefore(nextFetch)) return;
            nextFetch = now.plus(Duration.ofMinutes(15));
            try {
                jobs = merge(origin.fetch(client), now);
                fetchedAt = now;
                failed = false;
                nextFetch = now.plus(origin.refreshEvery());
            } catch (RuntimeException ex) {
                failed = true;
                log.warn("{} feed failed: {}", origin.source(), ex.toString());
            }
        }

        boolean usable(Instant now) {
            return fetchedAt != null && now.isBefore(fetchedAt.plus(MAX_AGE));
        }

        private List<ExternalJob> merge(List<ExternalJob> latest, Instant now) {
            var unique = new LinkedHashMap<Long, ExternalJob>();
            latest.forEach(job -> unique.putIfAbsent(job.id(), job));
            if (origin.keepsRecent()) {
                jobs.stream().filter(job -> job.postedAt() != null && job.postedAt().isAfter(now.minus(MAX_AGE)))
                        .forEach(job -> unique.putIfAbsent(job.id(), job));
            }
            return unique.values().stream().limit(MAX_PER_SOURCE).toList();
        }
    }
}
