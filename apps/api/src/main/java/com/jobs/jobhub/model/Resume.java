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

    @Lob
    @Column(nullable = false)
    private byte[] pdf;

    public Resume(int userId, byte[] pdf) {
        this.userId = userId;
        this.pdf = pdf;
    }
}
