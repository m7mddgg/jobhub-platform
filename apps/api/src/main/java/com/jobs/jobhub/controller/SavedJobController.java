package com.jobs.jobhub.controller;

import com.jobs.jobhub.model.SavedJob.Source;
import com.jobs.jobhub.service.SavedJobService;
import com.jobs.jobhub.service.SavedJobService.Listing;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/saved-jobs")
public class SavedJobController {
    private final SavedJobService saved;

    public SavedJobController(SavedJobService saved) {
        this.saved = saved;
    }

    @GetMapping
    public List<Listing> list(@AuthenticationPrincipal Jwt jwt) {
        return saved.list(Integer.parseInt(jwt.getSubject()));
    }

    @PutMapping("/{source}/{jobId}")
    public Listing save(@AuthenticationPrincipal Jwt jwt, @PathVariable Source source, @PathVariable long jobId) {
        return saved.save(Integer.parseInt(jwt.getSubject()), source, jobId);
    }

    @DeleteMapping("/{source}/{jobId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable Source source, @PathVariable long jobId) {
        saved.remove(Integer.parseInt(jwt.getSubject()), source, jobId);
    }
}
