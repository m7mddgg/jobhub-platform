package com.jobs.jobhub.listing;

import com.jobs.jobhub.model.SavedJob.Source;
import com.jobs.jobhub.repository.SeenJobRepository;
import com.jobs.jobhub.source.ExternalJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;

// Remembers when each listing first appeared, so an old project that is posted again does not look new.
// The database keeps it, because the server forgets everything in its memory when it goes to sleep.
@Service
public class SeenJobs {
    private static final Logger log = LoggerFactory.getLogger(SeenJobs.class);
    // The same listing can change its number within hours, which is no repost.
    private static final Duration REPOST = Duration.ofHours(24);

    private final SeenJobRepository rows;
    private final Map<String, SeenJob> known = new HashMap<>();
    private final Map<Long, Instant> earliest = new HashMap<>();
    private final Set<String> started = new HashSet<>();
    private boolean loaded;

    public SeenJobs(SeenJobRepository rows) {
        this.rows = rows;
    }

    public synchronized List<ExternalJob> mark(Source source, List<ExternalJob> jobs, Instant now) {
        if (!load(now)) return jobs;
        // Everything looks new on the very first read of a website, so its own dates count then.
        boolean first = started.add(source.name());
        var added = new ArrayList<SeenJob>();
        var marked = jobs.stream().map(job -> {
            var row = known.get(job.key());
            if (row == null) {
                Instant since = first && job.postedAt() != null && job.postedAt().isBefore(now) ? job.postedAt() : now;
                Instant before = earliest.get(job.fingerprint());
                row = new SeenJob(job.key(), job.fingerprint(), since, before != null && before.isBefore(since.minus(REPOST)) ? before : null);
                remember(row);
                added.add(row);
            }
            return job.seen(row.getFirstSeen(), row.getPostedBefore());
        }).toList();
        if (!added.isEmpty()) CompletableFuture.runAsync(() -> save(added));
        return marked;
    }

    private void remember(SeenJob row) {
        known.put(row.getId(), row);
        earliest.merge(row.getFingerprint(), row.getFirstSeen(), (a, b) -> a.isBefore(b) ? a : b);
        started.add(row.getId().substring(0, row.getId().indexOf('/')));
    }

    private boolean load(Instant now) {
        if (loaded) return true;
        try {
            rows.forget(now.minus(Duration.ofDays(120)), now.minus(Duration.ofDays(14)));
            for (var row : rows.findAll()) remember(row);
            loaded = true;
        } catch (RuntimeException ex) {
            // The projects matter more than their history.
            log.warn("The history of listings is not available: {}", ex.getClass().getSimpleName());
        }
        return loaded;
    }

    private void save(List<SeenJob> added) {
        try {
            rows.saveAll(added);
        } catch (RuntimeException ex) {
            log.warn("{} new listings were not remembered: {}", added.size(), ex.getClass().getSimpleName());
        }
    }
}
