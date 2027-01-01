package com.jobs.jobhub.controller;

import com.jobs.jobhub.listing.JobReport.Reason;
import com.jobs.jobhub.listing.JobReports;
import com.jobs.jobhub.model.SavedJob.Source;
import com.jobs.jobhub.service.AttemptLimiter;
import com.jobs.jobhub.service.RemoteJobService;
import com.jobs.jobhub.source.ExternalJob;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;

@RestController
@RequestMapping("/api/jobs/external")
public class RemoteJobController {
    private final RemoteJobService service;
    private final JobReports reports;
    private final AttemptLimiter limiter;

    public RemoteJobController(RemoteJobService service, JobReports reports, AttemptLimiter limiter) {
        this.service = service;
        this.reports = reports;
        this.limiter = limiter;
    }

    public record Details(ExternalJob job, String text) {}
    public record Report(@NotNull Reason reason) {}

    // Vercel keeps a copy of a complete list. Visitors get it at once, also while this server sleeps, and a copy older
    // than a minute is replaced in the background. The header does not reach browsers.
    // The list is large, and the host charges for the traffic, so one visitor cannot go around the copy all day.
    // Many people can share one address, so the limits leave room for them.
    @GetMapping
    public ResponseEntity<RemoteJobService.Feed> getExternalJobs(HttpServletRequest request) {
        String address = SessionCookies.address(request);
        if (address != null) {
            limiter.use("list " + address, 60, Duration.ofMinutes(1));
            limiter.use("list hour " + address, 1000, Duration.ofHours(1));
        }
        var feed = service.getFeed();
        var answer = ResponseEntity.ok();
        if (!feed.jobs().isEmpty() && feed.unavailable().isEmpty()) {
            // While the websites are read in the background, a newer list is only seconds away.
            boolean old = feed.fetchedAt().isBefore(Instant.now().minusSeconds(60));
            answer.header("Vercel-CDN-Cache-Control", "public, max-age=" + (old ? 10 : 60) + ", stale-while-revalidate=86400");
        }
        return answer.body(feed);
    }

    @GetMapping("/{source}/{id}")
    public Details details(@PathVariable Source source, @PathVariable long id) {
        var job = find(source, id);
        return new Details(job, job.text() != null ? job.text() : job.description());
    }

    @PostMapping("/{source}/{id}/reports")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void report(@PathVariable Source source, @PathVariable long id, @Valid @RequestBody Report form,
                       HttpServletRequest request) {
        var job = find(source, id);
        String address = String.valueOf(SessionCookies.address(request));
        limiter.use("report " + address, 10, Duration.ofHours(1));
        // A second click on the same project does not count as a second person.
        limiter.use("report " + address + " " + job.key(), 1, Duration.ofDays(1));
        reports.add(job, form.reason());
    }

    private ExternalJob find(Source source, long id) {
        return service.find(source, id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
