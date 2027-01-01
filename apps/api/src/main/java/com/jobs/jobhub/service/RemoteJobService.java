package com.jobs.jobhub.service;

import com.jobs.jobhub.listing.JobReports;
import com.jobs.jobhub.listing.JobReports.Summary;
import com.jobs.jobhub.listing.SeenJobs;
import com.jobs.jobhub.listing.SourceCopies;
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
import java.util.concurrent.Executor;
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
    private final Copies copies;
    private final Executor background;
    private boolean loaded;

    // fetchedAt is older while a website is being read again, and the jobs are then its last copy.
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

    interface Copies {
        Map<Source, SourceCopies.Copy> read();
        void save(Source source, List<ExternalJob> jobs, Instant fetchedAt);

        Copies NONE = new Copies() {
            public Map<Source, SourceCopies.Copy> read() { return Map.of(); }
            public void save(Source source, List<ExternalJob> jobs, Instant fetchedAt) {}
        };
    }

    @Autowired
    public RemoteJobService(List<JobSource> sources, SeenJobs seen, JobReports reports, SourceCopies copies) {
        this(sources, defaultClient(), Clock.systemUTC(), seen::mark, reports::summary, new Copies() {
            public Map<Source, SourceCopies.Copy> read() { return copies.read(); }
            public void save(Source source, List<ExternalJob> jobs, Instant fetchedAt) { copies.save(source, jobs, fetchedAt); }
        }, CompletableFuture::runAsync);
    }

    RemoteJobService(List<JobSource> sources, RestClient client, Clock clock) {
        this(sources, client, clock, (source, jobs, now) -> jobs, () -> Summary.EMPTY, Copies.NONE, Runnable::run);
    }

    RemoteJobService(List<JobSource> sources, RestClient client, Clock clock, History history, Supplier<Summary> reports,
                     Copies copies, Executor background) {
        this.client = client;
        this.history = history;
        this.reports = reports;
        this.clock = clock;
        this.copies = copies;
        this.background = background;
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

    // Asks the websites whose time has come, all at once. One that is down does not hide the others. Nobody waits for
    // a website that has a usable copy: it is read in the background. Returns the time of the oldest such copy.
    private Instant refresh(Instant now) {
        load();
        Instant oldest = now;
        var waiting = new ArrayList<CompletableFuture<Void>>();
        for (var source : sources) {
            var reading = source.refresh(now);
            if (reading.isDone()) continue;
            if (!source.usable(now)) waiting.add(reading);
            else if (source.fetchedAt.isBefore(oldest)) oldest = source.fetchedAt;
        }
        waiting.forEach(CompletableFuture::join);
        return oldest;
    }

    private synchronized void load() {
        if (loaded) return;
        loaded = true;
        try {
            var kept = copies.read();
            for (var source : sources) source.restore(kept.get(source.origin.source()));
        } catch (RuntimeException ex) {
            log.warn("The copies of the websites are not available: {}", ex.getClass().getSimpleName());
        }
    }

    public Feed getFeed() {
        Instant now = clock.instant();
        Instant fetchedAt = refresh(now);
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
        return new Feed(mixed, fetchedAt, stale, unavailable, summary.closed());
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
        private CompletableFuture<Void> reading = CompletableFuture.completedFuture(null);

        CachedSource(JobSource origin) {
            this.origin = origin;
        }

        // Visitors arriving together share one request to the website.
        synchronized CompletableFuture<Void> refresh(Instant now) {
            if (reading.isDone() && !now.isBefore(nextFetch)) {
                nextFetch = now.plus(Duration.ofMinutes(15));
                reading = CompletableFuture.runAsync(() -> read(now), background);
            }
            return reading;
        }

        private void read(Instant now) {
            try {
                var latest = history.mark(origin.source(), merge(origin.fetch(client), now), now);
                keep(latest, now);
                background.execute(() -> copies.save(origin.source(), latest, now));
            } catch (RuntimeException ex) {
                failed = true;
                log.warn("{} feed failed: {}", origin.source(), ex.toString());
            }
        }

        void restore(SourceCopies.Copy copy) {
            if (copy != null) keep(copy.jobs(), copy.fetchedAt());
        }

        private synchronized void keep(List<ExternalJob> latest, Instant time) {
            jobs = latest;
            fetchedAt = time;
            failed = false;
            nextFetch = time.plus(origin.refreshEvery());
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
