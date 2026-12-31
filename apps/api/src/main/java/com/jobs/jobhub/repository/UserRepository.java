package com.jobs.jobhub.repository;

import com.jobs.jobhub.model.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Integer> {
    // A legacy database may contain ambiguous emails. Never pick an arbitrary owner.
    @Query("select u from User u where lower(trim(u.email)) = :email")
    List<User> findAccounts(String email);

    // "like" is the text between two % signs, with ! in front of characters that mean something else to LIKE.
    @Query("select u from User u where lower(u.email) like :like escape '!' " +
            "or lower(concat(u.firstName, ' ', u.lastName)) like :like escape '!' order by u.id desc")
    Page<User> search(String like, Pageable page);

    long countByCreatedAtAfter(Instant time);

    // Nobody can change the account until the transaction ends.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> lock(int id);
}
