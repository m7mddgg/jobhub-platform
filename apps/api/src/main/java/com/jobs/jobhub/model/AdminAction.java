package com.jobs.jobhub.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

// What an administrator changed, and when. A deleted account is only a number here.
@Entity
@Table(name = "admin_actions")
@Getter
@NoArgsConstructor
public class AdminAction {
    public enum Kind { DELETE_ACCOUNT, HIDE_PROJECT, SHOW_PROJECT, IGNORE_REPORTS }

    @Id
    @JsonIgnore
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;
    @JsonIgnore
    @Column(name = "admin_id", nullable = false)
    private int adminId;
    @Enumerated(EnumType.STRING)
    @Column(name = "action", length = 20, nullable = false)
    private Kind action;
    @Column(name = "target", length = 60, nullable = false)
    private String target;
    @Column(name = "happened_at", nullable = false)
    private Instant happenedAt;

    public AdminAction(int adminId, Kind action, String target) {
        this.adminId = adminId;
        this.action = action;
        this.target = target;
        this.happenedAt = Instant.now();
    }

    // The number of a deleted account stays in the database.
    public String getTarget() {
        return action == Kind.DELETE_ACCOUNT ? "" : target;
    }
}
