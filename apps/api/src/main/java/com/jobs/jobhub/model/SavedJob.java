package com.jobs.jobhub.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.Length;
import org.hibernate.annotations.Nationalized;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name = "saved_jobs", uniqueConstraints = @UniqueConstraint(
        name = "uq_saved_job_owner_source_job", columnNames = {"user_id", "job_source", "job_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SavedJob {
    public enum Source { JobHub, Remotive, Freelancer, Jobicy, WeWorkRemotely, AiTrainer }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(name = "user_id", nullable = false)
    private int userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "job_source", length = 20, nullable = false)
    private Source source;

    @Column(name = "job_id", nullable = false)
    private long jobId;

    @Column(name = "saved_at", nullable = false)
    private Instant savedAt;

    // Keep the original listing when a local job is removed or a feed rotates.
    @Nationalized
    @Column(name = "job_snapshot", length = Length.LONG32, nullable = false)
    private String snapshot;

    public SavedJob(int userId, Source source, long jobId, String snapshot) {
        this.userId = userId;
        this.source = source;
        this.jobId = jobId;
        this.snapshot = snapshot;
        this.savedAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }
}
