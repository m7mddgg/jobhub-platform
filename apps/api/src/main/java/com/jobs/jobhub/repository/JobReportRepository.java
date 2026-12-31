package com.jobs.jobhub.repository;

import com.jobs.jobhub.listing.JobReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface JobReportRepository extends JpaRepository<JobReport, String> {
    List<JobReport> findTop100ByOrderByHiddenAscLastAtDesc();
}
