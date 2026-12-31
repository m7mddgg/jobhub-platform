package com.jobs.jobhub.repository;

import com.jobs.jobhub.model.Resume;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;

public interface ResumeRepository extends JpaRepository<Resume, Integer> {

    @Modifying
    @Query("delete from Resume x where x.userId = :userId")
    void deleteForUser(int userId);
}
