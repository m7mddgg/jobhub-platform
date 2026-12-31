package com.jobs.jobhub.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.Length;
import org.hibernate.annotations.Nationalized;

import java.time.Instant;

// A sign-up that waits for its emailed link. It becomes a user only after the link is opened.
@Entity
@Table(name = "pending_accounts", indexes = @Index(name = "ix_pending_email", columnList = "email"))
@Getter
@NoArgsConstructor
public class PendingAccount {
    @Id
    @Column(name = "token_hash", length = 64)
    private String tokenHash;

    @Nationalized
    @Column(name = "email", nullable = false)
    private String email;

    // The bcrypt hash, never the password itself.
    @Column(name = "password", nullable = false)
    private String password;

    // Name and profile fields as JSON.
    @Nationalized
    @Column(name = "details", length = Length.LONG32, nullable = false)
    private String details;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    public PendingAccount(String tokenHash, String email, String password, String details, Instant expiresAt) {
        this.tokenHash = tokenHash;
        this.email = email;
        this.password = password;
        this.details = details;
        this.expiresAt = expiresAt;
    }
}
