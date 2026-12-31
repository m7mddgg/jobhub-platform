package com.jobs.jobhub.repository;

import com.jobs.jobhub.model.SavedJob;
import com.jobs.jobhub.model.SavedJob.Source;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface SavedJobRepository extends JpaRepository<SavedJob, Long> {
    List<SavedJob> findByUserIdOrderBySavedAtDescIdDesc(int userId);

    Optional<SavedJob> findByUserIdAndSourceAndJobId(int userId, Source source, long jobId);

    @Transactional
    @Modifying
    @Query("delete from SavedJob s where s.userId = :userId and s.source = :source and s.jobId = :jobId")
    void remove(int userId, Source source, long jobId);

    @Modifying
    @Query("delete from SavedJob x where x.userId = :userId")
    void deleteForUser(int userId);
}
