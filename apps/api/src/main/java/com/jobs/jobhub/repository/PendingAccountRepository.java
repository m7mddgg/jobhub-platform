package com.jobs.jobhub.repository;

import com.jobs.jobhub.model.PendingAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

public interface PendingAccountRepository extends JpaRepository<PendingAccount, String> {
    long countByExpiresAtAfter(Instant time);

    @Transactional
    @Modifying
    @Query("delete from PendingAccount p where p.expiresAt <= :now")
    void deleteExpired(Instant now);

    @Transactional
    @Modifying
    @Query("delete from PendingAccount p where p.email = :email")
    void deleteForEmail(String email);
}
