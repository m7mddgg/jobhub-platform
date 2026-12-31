package com.jobs.jobhub.assistant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

// How many messages the assistant answered on one day. The messages themselves are never stored.
@Entity
@Table(name = "assistant_days")
@NoArgsConstructor
public class AssistantDay {
    @Id
    @Column(name = "day_date")
    private LocalDate day;
    @Column(name = "messages", nullable = false)
    private int messages;

    public int getMessages() {
        return messages;
    }
}
