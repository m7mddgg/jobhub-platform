package com.jobs.jobhub.controller;

import com.jobs.jobhub.service.RemoteJobService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RemoteJobController {
    private final RemoteJobService service;

    public RemoteJobController(RemoteJobService service) {
        this.service = service;
    }

    @GetMapping("/api/jobs/external")
    public RemoteJobService.Feed getExternalJobs() {
        return service.getFeed();
    }
}
