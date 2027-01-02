package com.jobs.jobhub.controller;

import com.jobs.jobhub.assistant.AssistantQuota;
import com.jobs.jobhub.assistant.AssistantService;
import com.jobs.jobhub.assistant.AssistantService.Part;
import com.jobs.jobhub.service.AttemptLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.List;

// Guests get one answer, and members can go on. It has limits per visitor and per day. The browser keeps the conversation and sends it each time.
@RestController
@RequestMapping("/api/assistant")
public class AssistantController {
    private static final int MAX_QUESTION = 600;
    // Marks a browser that already had its free answer.
    static final String GUEST = "JOBHUB_GUEST";

    private final AssistantService assistant;
    private final AssistantQuota quota;
    private final AttemptLimiter limiter;
    private final SessionCookies cookies;

    public AssistantController(AssistantService assistant, AssistantQuota quota, AttemptLimiter limiter,
                               SessionCookies cookies) {
        this.assistant = assistant;
        this.quota = quota;
        this.limiter = limiter;
        this.cookies = cookies;
    }

    public record Message(boolean visitor, @NotBlank @Size(max=4000) String text,
                          @NotNull @Size(max=5) List<@NotNull @Size(max=60) String> jobs) {}
    public record Conversation(@NotEmpty @Size(max=60) List<@NotNull @Valid Message> messages) {}
    public record Answer(List<Part> parts) {}

    @PostMapping
    public Answer ask(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Conversation form,
                      @CookieValue(name = GUEST, defaultValue = "") String used,
                      HttpServletRequest request, HttpServletResponse response) {
        if (!assistant.enabled()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The assistant is off");
        var last = form.messages().get(form.messages().size() - 1);
        if (!last.visitor() || last.text().length() > MAX_QUESTION) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        boolean guest = jwt == null;
        if (guest && (!used.isEmpty() || form.messages().stream().filter(Message::visitor).count() > 1)) throw signInFirst();
        String address = SessionCookies.address(request);
        if (address != null) {
            // Without cookies a guest could start over. Many people can share one address, so it is more than one.
            if (guest && !limiter.allows("assistant guest " + address, 10, Duration.ofDays(1))) throw signInFirst();
            limiter.use("assistant " + address, 20, Duration.ofMinutes(10));
            limiter.use("assistant day " + address, 60, Duration.ofDays(1));
        }
        quota.use();
        var answer = new Answer(assistant.answer(form.messages().stream()
                .map(message -> new AssistantService.Message(message.visitor(), message.text(), message.jobs())).toList(), guest));
        // After the answer, so a failure does not cost the guest the message.
        if (guest) cookies.add(request, response, GUEST, "1", "Strict", "/api/assistant", Duration.ofDays(365));
        return answer;
    }

    private static ResponseStatusException signInFirst() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in to continue");
    }
}
