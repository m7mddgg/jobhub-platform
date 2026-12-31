package com.jobs.jobhub.controller;

import com.jobs.jobhub.model.Resume;
import com.jobs.jobhub.repository.ResumeRepository;
import com.jobs.jobhub.service.UserService;
import com.jobs.jobhub.service.UserService.Profile;
import com.jobs.jobhub.service.UserService.ProfileUpdate;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/users/me")
public class UserController {
    private static final int MAX_PDF_BYTES = 2 * 1024 * 1024;
    private final UserService users;
    private final ResumeRepository resumes;

    public UserController(UserService users, ResumeRepository resumes) {
        this.users = users;
        this.resumes = resumes;
    }

    @GetMapping
    public Profile profile(@AuthenticationPrincipal Jwt jwt) {
        return users.profile(Integer.parseInt(jwt.getSubject()));
    }

    @PutMapping
    public Profile update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ProfileUpdate changes) {
        return users.update(Integer.parseInt(jwt.getSubject()), changes);
    }

    @PutMapping(value = "/cv", consumes = MediaType.APPLICATION_PDF_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void upload(@AuthenticationPrincipal Jwt jwt, HttpServletRequest request) throws IOException {
        byte[] pdf = request.getInputStream().readNBytes(MAX_PDF_BYTES + 1);
        if (pdf.length > MAX_PDF_BYTES) throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE);
        if (pdf.length < 5 || !new String(pdf, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expected a PDF");
        }
        var resume = new Resume(Integer.parseInt(jwt.getSubject()), pdf);
        try {
            resumes.save(resume);
        } catch (DataIntegrityViolationException sameTime) {
            // Two first uploads arrived together. The row exists now, so this one replaces it.
            resumes.save(resume);
        }
    }

    @GetMapping("/cv")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal Jwt jwt) {
        Resume cv = resumes.findById(Integer.parseInt(jwt.getSubject()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"my-cv.pdf\"")
                .cacheControl(CacheControl.noStore()).body(cv.getPdf());
    }
}

