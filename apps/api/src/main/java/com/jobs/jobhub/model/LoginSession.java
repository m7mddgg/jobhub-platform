package com.jobs.jobhub.model;

import jakarta.persistence.*;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "login_sessions", indexes = @Index(name = "ix_session_expiry", columnList = "expires_at"))
@NoArgsConstructor
public class LoginSession {
    @Id
    @Column(length = 36)
    private String id;
    @Column(name = "user_id", nullable = false)
    private int userId;
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    public LoginSession(String id, int userId, Instant expiresAt) {
        this.id = id;
        this.userId = userId;
        this.expiresAt = expiresAt;
    }
}
