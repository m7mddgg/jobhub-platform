package com.jobs.jobhub.listing;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

import java.time.Instant;

// When JobHub first saw a listing, and when an equal one appeared before it.
@Entity
@Table(name = "seen_jobs")
@Getter
@NoArgsConstructor
public class SeenJob implements Persistable<String> {
    @Id
    @Column(name = "job_key", length = 60)
    private String id;
    @Column(name = "fingerprint", nullable = false)
    private long fingerprint;
    @Column(name = "first_seen", nullable = false)
    private Instant firstSeen;
    @Column(name = "posted_before")
    private Instant postedBefore;

    public SeenJob(String id, long fingerprint, Instant firstSeen, Instant postedBefore) {
        this.id = id;
        this.fingerprint = fingerprint;
        this.firstSeen = firstSeen;
        this.postedBefore = postedBefore;
    }

    // Rows are only ever added, so there is no need to look for each one first.
    @Transient
    @Override
    public boolean isNew() {
        return true;
    }
}
