package com.jobs.jobhub.listing;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Nationalized;

import java.time.Instant;

// A search that a member keeps, so it is there on every device.
@Entity
@Table(name = "saved_searches")
@Getter
@NoArgsConstructor
public class SavedSearch {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;
    @Column(name = "user_id", nullable = false)
    private int userId;
    @Nationalized
    @Column(name = "words", length = 100, nullable = false)
    private String words;
    @Column(name = "source", length = 100, nullable = false)
    private String source;
    @Column(name = "egypt_only", nullable = false)
    private boolean egyptOnly;
    @Column(name = "min_pay", nullable = false)
    private int minPay;
    @Column(name = "kind", length = 20, nullable = false)
    private String kind;
    // Projects that appeared after this moment are new for the member.
    @Column(name = "seen_at", nullable = false)
    private Instant seenAt;

    public SavedSearch(int userId, String words, String source, boolean egyptOnly, int minPay, String kind, Instant now) {
        this.userId = userId;
        this.words = words;
        this.source = source;
        this.egyptOnly = egyptOnly;
        this.minPay = minPay;
        this.kind = kind;
        this.seenAt = now;
    }

    public void seen(Instant now) {
        seenAt = now;
    }
}
