package com.jobs.jobhub.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

// Connects a Google or LinkedIn account to a user, even if its email address changes later.
@Entity
@Table(name = "social_logins")
@Getter
@NoArgsConstructor
public class SocialLogin {
    // For example "google:1234567890".
    @Id
    @Column(name = "id", length = 300)
    private String id;
    @Column(name = "user_id", nullable = false)
    private int userId;

    public SocialLogin(String id, int userId) {
        this.id = id;
        this.userId = userId;
    }
}
