package com.jobs.jobhub.source;

import com.jobs.jobhub.model.SavedJob.Source;

import java.time.Instant;
import java.util.List;

// url is the listing's page on the source website. applyUrl opens another website directly, when the source gives it.
public record ExternalJob(Source source, long id, String title, String company, String jobType,
                          String location, String salary, String category, List<String> tags,
                          String url, String description, Instant postedAt, String applyUrl) {
    public ExternalJob(Source source, long id, String title, String company, String jobType,
                       String location, String salary, String category, List<String> tags,
                       String url, String description, Instant postedAt) {
        this(source, id, title, company, jobType, location, salary, category, tags, url, description, postedAt, null);
    }
}
