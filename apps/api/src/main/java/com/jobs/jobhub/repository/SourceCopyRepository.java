package com.jobs.jobhub.repository;

import com.jobs.jobhub.listing.SourceCopy;
import com.jobs.jobhub.model.SavedJob.Source;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SourceCopyRepository extends JpaRepository<SourceCopy, Source> {
}
