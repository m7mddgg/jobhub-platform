package com.jobs.jobhub.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "user_resumes")
@NoArgsConstructor
@Getter
public class Resume {
    @Id
    @Column(name = "user_id")
    private int userId;

    // A regular binary column works for PostgreSQL bytea and SQL Server varbinary(max).
    @Column(nullable = false, length = org.hibernate.Length.LONG32)
    private byte[] pdf;

    public Resume(int userId, byte[] pdf) {
        this.userId = userId;
        this.pdf = pdf;
    }
}
