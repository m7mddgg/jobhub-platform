package com.jobs.jobhub.repository;

import com.jobs.jobhub.model.Resume;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ResumeRepository extends JpaRepository<Resume, Integer> {}
