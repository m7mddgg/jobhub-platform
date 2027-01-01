package com.jobs.jobhub.listing;

import com.jobs.jobhub.model.SavedJob.Source;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

// The last good answer of one website, as packed JSON.
@Entity
@Table(name = "source_copies")
@Getter
@NoArgsConstructor
public class SourceCopy {
    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "source", length = 20)
    private Source source;
    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;
    @Column(name = "jobs", nullable = false, length = org.hibernate.Length.LONG32)
    private byte[] jobs;

    public SourceCopy(Source source, Instant fetchedAt, byte[] jobs) {
        this.source = source;
        this.fetchedAt = fetchedAt;
        this.jobs = jobs;
    }
}
