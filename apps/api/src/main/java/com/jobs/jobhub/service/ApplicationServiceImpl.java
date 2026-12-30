package com.jobs.jobhub.service;

import com.jobs.jobhub.enums.ApplicationStatus;
import com.jobs.jobhub.model.Application;
import com.jobs.jobhub.repository.ApplicationRepository.JobSummary;
import com.jobs.jobhub.repository.ApplicationRepository;
import com.jobs.jobhub.repository.JobRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ApplicationServiceImpl implements ApplicationService {
    private final ApplicationRepository applications;
    private final JobRepository jobs;

    public ApplicationServiceImpl(ApplicationRepository applications, JobRepository jobs) {
        this.applications = applications;
        this.jobs = jobs;
    }

    @Override
    @Transactional
    public Application applyApplication(int userId, int jobId) {
        if (jobId < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid job ID is required");
        }
        // Serialize applying with closing and concurrent submissions for the same listing.
        jobs.findActiveForUpdate(jobId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"));
        if (applications.existsByUserIdAndJobId(userId, jobId)) {
            throw alreadyApplied();
        }

        Application application = new Application();
        application.setUserId(userId);
        application.setJobId(jobId);
        return applications.saveAndFlush(application);
    }

    private ResponseStatusException alreadyApplied() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "You have already applied for this job");
    }

    @Override
    @Transactional(readOnly = true)
    public Page<HistoryItem> history(int userId, Pageable pageable) {
        var page = applications.findByUserIdOrderByAppliedAtDescIdDesc(userId, pageable);
        var ids = page.stream().map(Application::getJobId).toList();
        List<JobSummary> details = ids.isEmpty() ? List.of() : applications.historyJobs(ids);
        var listings = details.stream().collect(Collectors.toMap(JobSummary::getId, Function.identity()));
        return page.map(item -> {
            JobSummary job = listings.get(item.getJobId());
            return new HistoryItem(item.getId(), item.getUserId(), item.getJobId(), item.getStatus(),
                    item.getAppliedAt(), job == null ? null : job.getTitle(), job == null ? null : job.getCompany());
        });
    }

    @Override
    public List<Application> getAllApplicationsByJobId(int jobId) {
        return applications.findByJobId(jobId);
    }

    @Override
    @Transactional
    public Application patchApplication(int id, ApplicationStatus status) {
        if (status == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status is required");
        }
        Application application = applications.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
        application.setStatus(status);
        return application;
    }
}
