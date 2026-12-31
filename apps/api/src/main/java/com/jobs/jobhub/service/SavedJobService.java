package com.jobs.jobhub.service;

import com.jobs.jobhub.model.Job;
import com.jobs.jobhub.model.SavedJob;
import com.jobs.jobhub.model.SavedJob.Source;
import com.jobs.jobhub.repository.JobRepository;
import com.jobs.jobhub.repository.SavedJobRepository;
import com.jobs.jobhub.source.ExternalJob;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class SavedJobService {
    private final SavedJobRepository saved;
    private final JobRepository jobs;
    private final RemoteJobService remote;
    private final ObjectMapper json;

    public SavedJobService(SavedJobRepository saved, JobRepository jobs, RemoteJobService remote, ObjectMapper json) {
        this.saved = saved;
        this.jobs = jobs;
        this.remote = remote;
        this.json = json;
    }

    public record Listing(Source source, JsonNode job, Instant savedAt, boolean unavailable) {}

    @Transactional(readOnly = true)
    public List<Listing> list(int userId) {
        var entries = saved.findByUserIdOrderBySavedAtDescIdDesc(userId);
        var ids = entries.stream().filter(s -> s.getSource() == Source.JobHub)
                .map(s -> Math.toIntExact(s.getJobId())).toList();
        var live = jobs.findAllById(ids).stream().collect(Collectors.toMap(Job::getId, Function.identity()));
        return entries.stream().map(entry -> listing(entry, entry.getSource() == Source.JobHub
                ? live.get(Math.toIntExact(entry.getJobId())) : null)).toList();
    }

    public Listing save(int userId, Source source, long jobId) {
        validateId(source, jobId);
        var existing = saved.findByUserIdAndSourceAndJobId(userId, source, jobId);
        if (existing.isPresent()) return current(existing.get());

        // Resolve details on the server. A client cannot supply its own application link.
        Object job = source == Source.JobHub
                ? jobs.findById((int) jobId).orElseThrow(this::notFound) : findExternal(source, jobId);
        var entry = new SavedJob(userId, source, jobId, json.writeValueAsString(job));
        try {
            saved.saveAndFlush(entry);
        } catch (DataIntegrityViolationException conflict) {
            // A concurrent PUT may have committed first. Read it after the failed insert rolls back.
            return saved.findByUserIdAndSourceAndJobId(userId, source, jobId)
                    .map(this::current).orElseThrow(() -> conflict);
        }
        return new Listing(source, json.valueToTree(job), entry.getSavedAt(), false);
    }

    public void remove(int userId, Source source, long jobId) {
        validateId(source, jobId);
        saved.remove(userId, source, jobId);
    }

    private ExternalJob findExternal(Source source, long jobId) {
        var feed = remote.getFeed();
        return feed.jobs().stream().filter(job -> job.source() == source && job.id() == jobId).findFirst()
                .orElseThrow(() -> feed.unavailable().contains(source)
                        ? new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, source + " is unavailable")
                        : notFound());
    }

    private Listing current(SavedJob entry) {
        return listing(entry, entry.getSource() == Source.JobHub
                ? jobs.findById(Math.toIntExact(entry.getJobId())).orElse(null) : null);
    }

    private Listing listing(SavedJob entry, Job live) {
        JsonNode details = live == null ? json.readTree(entry.getSnapshot()) : json.valueToTree(live);
        return new Listing(entry.getSource(), details, entry.getSavedAt(),
                entry.getSource() == Source.JobHub && live == null);
    }

    private void validateId(Source source, long jobId) {
        if (jobId <= 0 || (source == Source.JobHub && jobId > Integer.MAX_VALUE)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid job ID");
        }
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found");
    }
}
