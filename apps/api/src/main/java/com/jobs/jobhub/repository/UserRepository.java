package com.jobs.jobhub.repository;

import com.jobs.jobhub.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface UserRepository extends JpaRepository<User, Integer> {
    // A legacy database may contain ambiguous emails. Never pick an arbitrary owner.
    @Query("select u from User u where lower(trim(u.email)) = :email")
    List<User> findAccounts(String email);
}
