package com.jobs.jobhub.source;

import com.jobs.jobhub.model.SavedJob.Source;

import java.time.Instant;
import java.util.List;

public record ExternalJob(Source source, long id, String title, String company, String jobType,
                          String location, String salary, String category, List<String> tags,
                          String url, String description, Instant postedAt) {}
