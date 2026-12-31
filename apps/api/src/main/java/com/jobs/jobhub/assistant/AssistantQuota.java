package com.jobs.jobhub.assistant;

import com.jobs.jobhub.repository.AssistantDayRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneOffset;

// Every message costs money or uses up a free plan. The database keeps the count, because the server forgets
// everything in its memory when it goes to sleep.
@Service
public class AssistantQuota {
    private final AssistantDayRepository days;
    private final int limit;

    public AssistantQuota(AssistantDayRepository days, @Value("${JOBHUB_AI_DAILY:300}") int limit) {
        this.days = days;
        this.limit = limit;
    }

    public int limit() {
        return limit;
    }

    public int used() {
        return days.findById(today()).map(AssistantDay::getMessages).orElse(0);
    }

    public void use() {
        var today = today();
        if (days.add(today, limit) == 1) return;
        try {
            if (!days.existsById(today)) {
                days.start(today);
                return;
            }
        } catch (DataIntegrityViolationException another) {
            // Several visitors sent the first message of the day together, and one of them added the row.
        }
        if (days.add(today, limit) == 1) return;
        throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "No messages left today");
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneOffset.UTC);
    }
}
