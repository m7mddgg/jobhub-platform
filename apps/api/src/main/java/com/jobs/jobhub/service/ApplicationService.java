package com.jobs.jobhub.service;

import com.jobs.jobhub.enums.ApplicationStatus;
import com.jobs.jobhub.model.Application;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;

public interface ApplicationService {
    record HistoryItem(int id, int userId, int jobId, ApplicationStatus status,
                       LocalDateTime appliedAt, String jobTitle, String company) {}

    Application applyApplication(int userId, int jobId);

    Page<HistoryItem> history(int userId, Pageable pageable);

    List<Application> getAllApplicationsByJobId(int jobId);

    Application patchApplication(int id, ApplicationStatus status);
}
