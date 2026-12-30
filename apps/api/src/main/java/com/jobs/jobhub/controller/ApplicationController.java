package com.jobs.jobhub.controller;

import com.jobs.jobhub.enums.ApplicationStatus;
import com.jobs.jobhub.model.Application;
import com.jobs.jobhub.service.ApplicationService;
import com.jobs.jobhub.service.ApplicationService.HistoryItem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/applications")
public class ApplicationController {
    private final ApplicationService applications;

    public ApplicationController(ApplicationService applications) {
        this.applications = applications;
    }

    public record ApplyRequest(int jobId) {}
    public record StatusUpdate(ApplicationStatus status) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Application applyForJob(@AuthenticationPrincipal Jwt jwt, @RequestBody ApplyRequest request) {
        return applications.applyApplication(Integer.parseInt(jwt.getSubject()), request.jobId());
    }

    @GetMapping("/me")
    public List<HistoryItem> myApplications(@AuthenticationPrincipal Jwt jwt) {
        return applications.history(Integer.parseInt(jwt.getSubject()), Pageable.unpaged()).getContent();
    }

    @GetMapping("/me/page")
    public Page<HistoryItem> myApplicationPage(@AuthenticationPrincipal Jwt jwt,
                                                @RequestParam(defaultValue = "0") int pageNumber,
                                                @RequestParam(defaultValue = "5") int pageSize) {
        if (pageNumber < 0 || pageSize < 1 || pageSize > 100 || (long) pageNumber * pageSize > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page");
        }
        return applications.history(Integer.parseInt(jwt.getSubject()), PageRequest.of(pageNumber, pageSize));
    }

    @GetMapping("/job/{jobId}")
    public List<Application> getApplicationsForJob(@PathVariable int jobId) {
        return applications.getAllApplicationsByJobId(jobId);
    }

    @PatchMapping("/{id}")
    public Application patchApplication(@PathVariable int id, @RequestBody StatusUpdate update) {
        return applications.patchApplication(id, update.status());
    }
}
