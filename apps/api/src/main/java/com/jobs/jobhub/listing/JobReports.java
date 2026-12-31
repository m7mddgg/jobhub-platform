package com.jobs.jobhub.listing;

import com.jobs.jobhub.listing.JobReport.Reason;
import com.jobs.jobhub.repository.JobReportRepository;
import com.jobs.jobhub.source.ExternalJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class JobReports {
    private static final Logger log = LoggerFactory.getLogger(JobReports.class);
    // One person can be wrong, so the page says it only after a second report.
    private static final int ENOUGH = 2;

    private final JobReportRepository reports;
    private volatile Summary summary;

    // hidden: taken off the page. closed: visitors say that these are closed.
    public record Summary(Set<String> hidden, Map<String, Integer> closed) {
        public static final Summary EMPTY = new Summary(Set.of(), Map.of());
    }

    public JobReports(JobReportRepository reports) {
        this.reports = reports;
    }

    public Summary summary() {
        var current = summary;
        if (current != null) return current;
        try {
            return summary = read();
        } catch (RuntimeException ex) {
            log.warn("The reports are not available: {}", ex.getClass().getSimpleName());
            return Summary.EMPTY;
        }
    }

    private Summary read() {
        var all = reports.findAll();
        return new Summary(all.stream().filter(JobReport::isHidden).map(JobReport::getId).collect(Collectors.toSet()),
                all.stream().filter(report -> report.getClosed() >= ENOUGH)
                        .collect(Collectors.toMap(JobReport::getId, JobReport::getClosed)));
    }

    public synchronized void add(ExternalJob job, Reason reason) {
        var report = reports.findById(job.key()).orElseGet(() -> new JobReport(job.key(), job.title(), job.url()));
        report.add(reason, Instant.now());
        reports.save(report);
        summary = null;
    }

    public List<JobReport> newest() {
        return reports.findTop100ByOrderByHiddenAscLastAtDesc();
    }

    public synchronized void hide(String key, boolean hidden) {
        var report = reports.findById(key).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        report.hide(hidden);
        reports.save(report);
        summary = null;
    }

    public synchronized void dismiss(String key) {
        reports.findById(key).ifPresent(reports::delete);
        summary = null;
    }
}
