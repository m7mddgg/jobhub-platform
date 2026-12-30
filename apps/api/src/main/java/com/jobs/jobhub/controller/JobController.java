package com.jobs.jobhub.controller;

import com.jobs.jobhub.model.Job;
import com.jobs.jobhub.service.JobService;
import com.jobs.jobhub.service.JobService.JobInput;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;

@RestController
@RequestMapping("/api/jobs")
public class JobController {

    private final JobService jobService;

    public JobController(JobService jobService) {
        this.jobService = jobService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Job createJob(@RequestBody JobInput job) {
        return jobService.createJob(job);
    }

    @GetMapping
    public List<Job> getAllJobs() {
        return jobService.getAllJobs();
    }

    @PutMapping("/{id}")
    public Job updateJob(@PathVariable int id, @RequestBody JobInput job) {
        return jobService.updateJob(id, job);
    }

    @PatchMapping("/{id}")
    public Job patchJob(@PathVariable int id, @RequestBody ObjectNode job) {
        return jobService.patchJob(id, job);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteJob(@PathVariable int id) {
        jobService.deleteJob(id);
        return ResponseEntity.noContent().build();
    }
}
