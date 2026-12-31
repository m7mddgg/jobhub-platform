package com.jobs.jobhub.model;

import jakarta.persistence.*;
import lombok.NoArgsConstructor;

import java.time.Instant;

// Counts the emails of the last day. It does not say who received them.
@Entity
@Table(name = "sent_emails")
@NoArgsConstructor
public class SentEmail {
    public enum Kind { SIGN_UP, RESET }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;
    @Enumerated(EnumType.STRING)
    @Column(name = "kind", length = 20, nullable = false)
    private Kind kind;
    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    public SentEmail(Kind kind, Instant sentAt) {
        this.kind = kind;
        this.sentAt = sentAt;
    }
}
