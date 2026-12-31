package com.jobs.jobhub.repository;

import com.jobs.jobhub.assistant.AssistantDay;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

public interface AssistantDayRepository extends JpaRepository<AssistantDay, LocalDate> {
    @Transactional
    @Modifying
    @Query("update AssistantDay d set d.messages = d.messages + 1 where d.day = :day and d.messages < :max")
    int add(LocalDate day, int max);

    // save() would first read the row, and could then write 1 over a count that another visitor just started.
    @Transactional
    @Modifying
    @Query("insert into AssistantDay (day, messages) values (:day, 1)")
    void start(LocalDate day);
}
