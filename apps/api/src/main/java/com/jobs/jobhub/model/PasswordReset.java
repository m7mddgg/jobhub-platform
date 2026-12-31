package com.jobs.jobhub.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "password_resets")
@Getter
@NoArgsConstructor
public class PasswordReset {
    // Only the SHA-256 of the emailed code is stored, so a copy of the database cannot open an account.
    @Id
    @Column(name = "token_hash", length = 64)
    private String tokenHash;
    @Column(name = "user_id", nullable = false)
    private int userId;
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    public PasswordReset(String tokenHash, int userId, Instant expiresAt) {
        this.tokenHash = tokenHash;
        this.userId = userId;
        this.expiresAt = expiresAt;
    }
}
