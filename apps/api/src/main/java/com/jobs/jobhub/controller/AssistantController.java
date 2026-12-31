package com.jobs.jobhub.controller;

import com.jobs.jobhub.assistant.AssistantQuota;
import com.jobs.jobhub.assistant.AssistantService;
import com.jobs.jobhub.assistant.AssistantService.Part;
import com.jobs.jobhub.service.AttemptLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.List;

// Open to everyone, so it has limits per visitor and per day. The browser keeps the conversation and sends it each time.
@RestController
@RequestMapping("/api/assistant")
public class AssistantController {
    private static final int MAX_QUESTION = 600;

    private final AssistantService assistant;
    private final AssistantQuota quota;
    private final AttemptLimiter limiter;

    public AssistantController(AssistantService assistant, AssistantQuota quota, AttemptLimiter limiter) {
        this.assistant = assistant;
        this.quota = quota;
        this.limiter = limiter;
    }

    public record Message(boolean visitor, @NotBlank @Size(max=4000) String text,
                          @NotNull @Size(max=5) List<@NotNull @Size(max=60) String> jobs) {}
    public record Conversation(@NotEmpty @Size(max=60) List<@NotNull @Valid Message> messages) {}
    public record Answer(List<Part> parts) {}

    @PostMapping
    public Answer ask(@Valid @RequestBody Conversation form, HttpServletRequest request) {
        if (!assistant.enabled()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The assistant is off");
        var last = form.messages().get(form.messages().size() - 1);
        if (!last.visitor() || last.text().length() > MAX_QUESTION) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        String address = SessionCookies.address(request);
        if (address != null) {
            limiter.use("assistant " + address, 20, Duration.ofMinutes(10));
            limiter.use("assistant day " + address, 60, Duration.ofDays(1));
        }
        quota.use();
        return new Answer(assistant.answer(form.messages().stream()
                .map(message -> new AssistantService.Message(message.visitor(), message.text(), message.jobs())).toList()));
    }
}
