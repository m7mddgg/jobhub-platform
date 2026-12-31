package com.jobs.jobhub.repository;

import com.jobs.jobhub.model.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Integer> {
    // A legacy database may contain ambiguous emails. Never pick an arbitrary owner.
    @Query("select u from User u where lower(trim(u.email)) = :email")
    List<User> findAccounts(String email);

    // Nobody can change the account until the transaction ends.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> lock(int id);
}
