package com.jobs.jobhub.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.jobs.jobhub.model.Job;
import jakarta.validation.constraints.*;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.util.List;

public interface JobService {
    @JsonIgnoreProperties({"id", "createdAt", "closedAt"})
    record JobInput(@NotBlank @Size(max = 150) String title,
                    @NotBlank @Size(max = 150) String company,
                    @NotBlank @Size(max = 2000) String description,
                    @Size(max = 500) String requiredSkills,
                    @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal salary,
                    @Size(max = 150) String location,
                    @NotBlank String jobType) {}

    Job createJob(JobInput job);

    List<Job> getAllJobs();

    Job updateJob(int id, JobInput job);

    Job patchJob(int id, ObjectNode updates);

    void deleteJob(int id);
}
