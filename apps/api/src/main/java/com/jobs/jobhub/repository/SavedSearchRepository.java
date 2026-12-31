package com.jobs.jobhub.repository;

import com.jobs.jobhub.listing.SavedSearch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface SavedSearchRepository extends JpaRepository<SavedSearch, Long> {
    List<SavedSearch> findByUserIdOrderById(int userId);
    Optional<SavedSearch> findByIdAndUserId(long id, int userId);

    @Transactional
    @Modifying
    @Query("delete from SavedSearch s where s.userId = :userId")
    void deleteForUser(int userId);
}
