package com.jobs.jobhub.repository;

import com.jobs.jobhub.model.AdminAction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AdminActionRepository extends JpaRepository<AdminAction, Long> {
    List<AdminAction> findTop10ByOrderByIdDesc();
}
