package com.jobs.jobhub.service;

import com.jobs.jobhub.enums.JobType;
import com.jobs.jobhub.model.Job;
import com.jobs.jobhub.repository.JobRepository;
import jakarta.validation.Validator;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;

@Service
public class JobServiceImpl implements JobService {
    private final JobRepository jobs;
    private final Validator validator;
    private final ObjectMapper json;

    public JobServiceImpl(JobRepository jobs, Validator validator, ObjectMapper json) {
        this.jobs = jobs;
        this.validator = validator;
        this.json = json;
    }

    @Override
    public Job createJob(JobInput form) {
        return jobs.save(apply(new Job(), form));
    }

    @Override
    public List<Job> getAllJobs() {
        return jobs.findAll();
    }

    @Override
    @Transactional
    public Job updateJob(int id, JobInput form) {
        return apply(activeJob(id), form);
    }

    @Override
    @Transactional
    public Job patchJob(int id, ObjectNode updates) {
        Job job = activeJob(id);
        // Omitted fields stay unchanged. An explicit null clears an optional field.
        ObjectNode merged = json.valueToTree(job);
        merged.setAll(updates);
        try {
            return apply(job, json.treeToValue(merged, JobInput.class));
        } catch (JacksonException ex) {
            throw invalidJob();
        }
    }

    @Override
    @Transactional
    public void deleteJob(int id) {
        jobs.delete(activeJob(id));
    }

    private Job activeJob(int id) {
        return jobs.findActiveForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found"));
    }

    private Job apply(Job job, JobInput form) {
        if (!validator.validate(form).isEmpty()) throw invalidJob();
        try {
            job.setJobType(JobType.valueOf(form.jobType().strip()));
        } catch (IllegalArgumentException ex) {
            throw invalidJob();
        }
        job.setTitle(form.title().strip());
        job.setCompany(form.company().strip());
        job.setDescription(form.description().strip());
        job.setRequiredSkills(optional(form.requiredSkills()));
        job.setLocation(optional(form.location()));
        job.setSalary(form.salary());
        return job;
    }

    private static String optional(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static ResponseStatusException invalidJob() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid job details");
    }
}
