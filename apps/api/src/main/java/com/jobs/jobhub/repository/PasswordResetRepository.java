package com.jobs.jobhub.repository;

import com.jobs.jobhub.model.PasswordReset;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

public interface PasswordResetRepository extends JpaRepository<PasswordReset, String> {
    @Transactional
    @Modifying
    @Query("delete from PasswordReset r where r.expiresAt <= :now")
    void deleteExpired(Instant now);

    @Modifying
    @Query("delete from PasswordReset r where r.tokenHash = :tokenHash")
    int use(String tokenHash);

    @Modifying
    @Query("delete from PasswordReset r where r.userId = :userId")
    void deleteForUser(int userId);
}
