package com.jobs.jobhub.repository;

import com.jobs.jobhub.model.SentEmail;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

public interface SentEmailRepository extends JpaRepository<SentEmail, Long> {
    int countByKindAndSentAtAfter(SentEmail.Kind kind, Instant time);

    @Transactional
    @Modifying
    @Query("delete from SentEmail e where e.sentAt <= :time")
    void deleteUntil(Instant time);
}
