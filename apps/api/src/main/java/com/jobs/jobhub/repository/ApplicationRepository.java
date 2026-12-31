package com.jobs.jobhub.repository;

import com.jobs.jobhub.model.Application;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ApplicationRepository extends JpaRepository<Application, Integer> {
    Page<Application> findByUserIdOrderByAppliedAtDescIdDesc(int userId, Pageable pageable);

    List<Application> findByJobId(int jobId);

    boolean existsByUserIdAndJobId(int userId, int jobId);

    interface JobSummary {
        int getId();
        String getTitle();
        String getCompany();
    }

    // A member's history keeps the job title after a listing leaves the public catalogue.
    @Query(value = "select id, title, company from jobs where id in (:ids)", nativeQuery = true)
    List<JobSummary> historyJobs(@Param("ids") List<Integer> ids);

    @Modifying
    @Query("delete from Application x where x.userId = :userId")
    void deleteForUser(int userId);
}
