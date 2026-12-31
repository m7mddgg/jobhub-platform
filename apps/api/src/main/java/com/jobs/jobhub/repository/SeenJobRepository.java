package com.jobs.jobhub.repository;

import com.jobs.jobhub.listing.SeenJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

public interface SeenJobRepository extends JpaRepository<SeenJob, String> {
    // Freelancer.com adds hundreds of projects a day, so they are forgotten sooner.
    @Transactional
    @Modifying
    @Query("delete from SeenJob s where s.firstSeen < :old or (s.id like 'Freelancer/%' and s.firstSeen < :freelancer)")
    void forget(Instant old, Instant freelancer);
}
