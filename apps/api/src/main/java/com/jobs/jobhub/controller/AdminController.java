package com.jobs.jobhub.controller;

import com.jobs.jobhub.service.AdminService;
import com.jobs.jobhub.service.AdminService.Members;
import com.jobs.jobhub.service.AdminService.Overview;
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

// SecurityConfig lets only administrators in.
@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AdminService admin;

    public AdminController(AdminService admin) {
        this.admin = admin;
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
    public void delete(@PathVariable int id, @AuthenticationPrincipal Jwt jwt) {
        try {
            admin.delete(id, Integer.parseInt(jwt.getSubject()));
        } catch (DataIntegrityViolationException busy) {
            // The member saved something at the same moment. Nothing was deleted, so trying again works.
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The account is in use");
        }
    }
}
