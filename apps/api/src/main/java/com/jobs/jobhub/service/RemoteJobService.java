package com.jobs.jobhub.service;

import com.jobs.jobhub.listing.JobReports;
import com.jobs.jobhub.listing.JobReports.Summary;
import com.jobs.jobhub.listing.SeenJobs;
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
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;

@Service
public class RemoteJobService {
    private static final Logger log = LoggerFactory.getLogger(RemoteJobService.class);
    private static final Duration MAX_AGE = Duration.ofDays(1);
    // Some websites never remove old listings, so they are treated as closed after this time.
    private static final Duration MAX_LISTING_AGE = Duration.ofDays(60);
    private static final int MAX_PER_SOURCE = 200;

    private final RestClient client;
    private final Clock clock;
    private final List<CachedSource> sources;
    private final History history;
    private final Supplier<Summary> reports;

    // reportedClosed: listings that several visitors reported as closed, with the number of reports.
    public record Feed(List<ExternalJob> jobs, Instant fetchedAt, boolean stale, List<Source> unavailable,
                       Map<String, Integer> reportedClosed) {
        public Feed(List<ExternalJob> jobs, Instant fetchedAt, boolean stale, List<Source> unavailable) {
            this(jobs, fetchedAt, stale, unavailable, Map.of());
        }
    }

    interface History {
        List<ExternalJob> mark(Source source, List<ExternalJob> jobs, Instant now);
    }

    @Autowired
    public RemoteJobService(List<JobSource> sources, SeenJobs seen, JobReports reports) {
        this(sources, defaultClient(), Clock.systemUTC(), seen::mark, reports::summary);
    }

    RemoteJobService(List<JobSource> sources, RestClient client, Clock clock) {
        this(sources, client, clock, (source, jobs, now) -> jobs, () -> Summary.EMPTY);
    }

    RemoteJobService(List<JobSource> sources, RestClient client, Clock clock, History history, Supplier<Summary> reports) {
        this.client = client;
        this.history = history;
        this.reports = reports;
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

    public record SourceStatus(Source source, int jobs, Instant fetchedAt, boolean working) {}

    public List<SourceStatus> status() {
        refresh(clock.instant());
        return sources.stream().map(source -> new SourceStatus(source.origin.source(), source.jobs.size(),
                source.fetchedAt, source.fetchedAt != null && !source.failed)).toList();
    }

    // Ask all websites at the same time. One that is down does not hide the others.
    private void refresh(Instant now) {
        sources.stream().map(source -> CompletableFuture.runAsync(() -> source.refresh(now)))
                .toList().forEach(CompletableFuture::join);
    }

    public Feed getFeed() {
        Instant now = clock.instant();
        refresh(now);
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
        var summary = reports.get();
        jobs.removeIf(job -> summary.hidden().contains(job.key()));
        jobs.sort(Comparator.comparing(ExternalJob::postedAt, Comparator.nullsLast(Comparator.reverseOrder())));
        // Mix the AI training platforms first, then mix them with the other websites.
        var mixed = takeTurns(takeTurns(jobs, job -> job.source() == Source.AiTrainer ? job.company() : job.source()),
                ExternalJob::source);
        return new Feed(mixed, now, stale, unavailable, summary.closed());
    }

    public Optional<ExternalJob> find(Source source, long id) {
        return getFeed().jobs().stream().filter(job -> job.source() == source && job.id() == id).findFirst();
    }

    // One listing from each group, then the second of each group, and so on.
    // Freelancer.com posts every few minutes, so it goes last in each round instead of filling the first page.
    private static List<ExternalJob> takeTurns(List<ExternalJob> jobs, Function<ExternalJob, Object> group) {
        record Turn(ExternalJob job, int round) {}
        var rounds = new HashMap<Object, Integer>();
        return jobs.stream().map(job -> new Turn(job, rounds.merge(group.apply(job), 1, Integer::sum)))
                .sorted(Comparator.comparingInt(Turn::round)
                        .thenComparing(turn -> turn.job().source() == Source.Freelancer))
                .map(Turn::job).toList();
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
                jobs = history.mark(origin.source(), merge(origin.fetch(client), now), now);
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
            // One project with several links counts once.
            var same = new HashSet<List<Object>>();
            latest.stream().filter(job -> job.postedAt() == null || job.postedAt().isAfter(now.minus(MAX_LISTING_AGE)))
                    .filter(job -> same.add(Arrays.asList(job.fingerprint(), job.location(), job.salary()))).forEach(job -> unique.putIfAbsent(job.id(), job.checked(now)));
            if (origin.keepsRecent()) {
                jobs.stream().filter(job -> job.postedAt() != null && job.postedAt().isAfter(now.minus(MAX_AGE)))
                        .forEach(job -> unique.putIfAbsent(job.id(), job));
            }
            return unique.values().stream().limit(MAX_PER_SOURCE).toList();
        }
    }
}
