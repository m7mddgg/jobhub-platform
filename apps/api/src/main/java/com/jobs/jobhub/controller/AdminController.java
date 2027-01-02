package com.jobs.jobhub.controller;

import com.jobs.jobhub.listing.JobReport;
import com.jobs.jobhub.listing.JobReports;
import com.jobs.jobhub.model.AdminAction;
import com.jobs.jobhub.model.AdminAction.Kind;
import com.jobs.jobhub.model.SavedJob.Source;
import com.jobs.jobhub.repository.AdminActionRepository;
import com.jobs.jobhub.service.AdminService;
import com.jobs.jobhub.service.AdminService.Members;
import com.jobs.jobhub.service.AdminService.Overview;
import com.jobs.jobhub.service.PublicIds;
import com.jobs.jobhub.service.UserService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

// SecurityConfig lets only administrators in.
@RestController
@RequestMapping("/api/admin")
public class AdminController {
    // Someone who finds the page open must not be able to delete accounts.
    private static final Duration RECENT = Duration.ofMinutes(10);
    private final AdminService admin;
    private final JobReports reports;
    private final AdminActionRepository actions;
    private final PublicIds ids;

    public AdminController(AdminService admin, JobReports reports, AdminActionRepository actions, PublicIds ids) {
        this.admin = admin;
        this.reports = reports;
        this.actions = actions;
        this.ids = ids;
    }

    @GetMapping("/overview")
    public Overview overview() {
        return admin.overview();
    }

    @GetMapping("/members")
    public Members members(@RequestParam(defaultValue = "") @Size(max=100) @Pattern(regexp=UserService.NO_NUL) String search,
                           @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page) {
        return admin.members(search, page);
    }

    @DeleteMapping("/members/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id, @AuthenticationPrincipal Jwt jwt) {
        if (jwt.getIssuedAt().isBefore(Instant.now().minus(RECENT))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Sign in again");
        }
        try {
            admin.delete((int) ids.read(PublicIds.Kind.MEMBER, id), idOf(jwt));
        } catch (DataIntegrityViolationException busy) {
            // The member saved something at the same moment. Nothing was deleted, so trying again works.
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The account is in use");
        }
    }

    @GetMapping("/reports")
    public List<JobReport> reports() {
        return reports.newest();
    }

    @PutMapping("/reports/{source}/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void hide(@PathVariable Source source, @PathVariable long id, @RequestParam boolean hidden,
                     @AuthenticationPrincipal Jwt jwt) {
        reports.hide(source + "/" + id, hidden);
        actions.save(new AdminAction(idOf(jwt), hidden ? Kind.HIDE_PROJECT : Kind.SHOW_PROJECT, source + "/" + id));
    }

    @DeleteMapping("/reports/{source}/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dismiss(@PathVariable Source source, @PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        reports.dismiss(source + "/" + id);
        actions.save(new AdminAction(idOf(jwt), Kind.IGNORE_REPORTS, source + "/" + id));
    }

    @GetMapping("/actions")
    public List<AdminAction> actions() {
        return actions.findTop10ByOrderByIdDesc();
    }

    private static int idOf(Jwt jwt) {
        return Integer.parseInt(jwt.getSubject());
    }
}
