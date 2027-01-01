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
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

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

    // An open page asks for this list every 15 minutes. It is large, and the host charges for the traffic, so one
    // visitor cannot ask for it all day. Many people can share one address, so the limits leave room for them.
    @GetMapping
    public RemoteJobService.Feed getExternalJobs(HttpServletRequest request) {
        String address = SessionCookies.address(request);
        if (address != null) {
            limiter.use("list " + address, 60, Duration.ofMinutes(1));
            limiter.use("list hour " + address, 1000, Duration.ofHours(1));
        }
        return service.getFeed();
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
