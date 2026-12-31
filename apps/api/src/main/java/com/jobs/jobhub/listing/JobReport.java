package com.jobs.jobhub.listing;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Nationalized;

import java.time.Instant;

// What visitors reported about one listing. Only numbers are kept, not who reported.
@Entity
@Table(name = "job_reports")
@Getter
@NoArgsConstructor
public class JobReport {
    public enum Reason { CLOSED, WRONG_LINK, WRONG_DETAILS, SCAM }

    @Id
    @Column(name = "job_key", length = 60)
    private String id;
    @Nationalized
    @Column(name = "title", length = 300, nullable = false)
    private String title;
    @Column(name = "url", length = 1000, nullable = false)
    private String url;
    @Column(name = "closed", nullable = false)
    private int closed;
    @Column(name = "wrong_link", nullable = false)
    private int wrongLink;
    @Column(name = "wrong_details", nullable = false)
    private int wrongDetails;
    @Column(name = "scam", nullable = false)
    private int scam;
    @Column(name = "last_at", nullable = false)
    private Instant lastAt;
    // An administrator took it off the page.
    @Column(name = "hidden", nullable = false)
    private boolean hidden;

    public JobReport(String id, String title, String url) {
        this.id = id;
        this.title = title.length() > 300 ? title.substring(0, 300) : title;
        this.url = url.length() > 1000 ? url.substring(0, 1000) : url;
    }

    public void add(Reason reason, Instant now) {
        switch (reason) {
            case CLOSED -> closed++;
            case WRONG_LINK -> wrongLink++;
            case WRONG_DETAILS -> wrongDetails++;
            case SCAM -> scam++;
        }
        lastAt = now;
    }

    public void hide(boolean hidden) {
        this.hidden = hidden;
    }
}
