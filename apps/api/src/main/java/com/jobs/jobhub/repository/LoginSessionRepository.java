package com.jobs.jobhub.repository;

import com.jobs.jobhub.model.LoginSession;
import com.jobs.jobhub.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface LoginSessionRepository extends JpaRepository<LoginSession, String> {
    @Query("select u from User u join LoginSession s on u.id = s.userId " +
            "where s.id = :sessionId and u.id = :userId and s.expiresAt > :now")
    Optional<User> currentAccount(String sessionId, int userId, Instant now);

    @Modifying
    @Query("delete from LoginSession s where s.expiresAt <= :now")
    void deleteExpired(Instant now);

    @Modifying
    @Query("delete from LoginSession s where s.userId = :userId")
    void deleteForUser(int userId);
}
