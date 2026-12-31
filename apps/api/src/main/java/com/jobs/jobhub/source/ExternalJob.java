package com.jobs.jobhub.source;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.jobs.jobhub.model.SavedJob.Source;

import java.time.Instant;
import java.util.List;

// url is the listing's page on the source website. applyUrl opens another website directly, when the source gives it.
// checkedAt: the last time the source still listed it. firstSeen: when JobHub first saw it. postedBefore: when an equal
// listing appeared earlier. text: the full description, which only the page of one job needs.
public record ExternalJob(Source source, long id, String title, String company, String jobType,
                          String location, String salary, String category, List<String> tags,
                          String url, String description, Instant postedAt, String applyUrl,
                          @JsonInclude(JsonInclude.Include.NON_NULL) Facts facts,
                          @JsonInclude(JsonInclude.Include.NON_NULL) Instant checkedAt,
                          @JsonInclude(JsonInclude.Include.NON_NULL) Instant firstSeen,
                          @JsonInclude(JsonInclude.Include.NON_NULL) Instant postedBefore,
                          @JsonIgnore String text) {
    public ExternalJob(Source source, long id, String title, String company, String jobType,
                       String location, String salary, String category, List<String> tags,
                       String url, String description, Instant postedAt) {
        this(source, id, title, company, jobType, location, salary, category, tags, url, description, postedAt,
                null, null, null, null, null, null);
    }

    public String key() {
        return source + "/" + id;
    }

    // The same project under another number. Different clients on Freelancer.com use the same titles.
    public long fingerprint() {
        String details = source == Source.Freelancer && description != null ? description : "";
        return FeedTools.idFor((company + "|" + title + "|" + details).toLowerCase());
    }

    public ExternalJob withFacts(Facts facts, String text) {
        return new ExternalJob(source, id, title, company, jobType, location, salary, category, tags, url, description,
                postedAt, applyUrl, facts, checkedAt, firstSeen, postedBefore, text);
    }

    public ExternalJob checked(Instant time) {
        return checkedAt != null ? this : new ExternalJob(source, id, title, company, jobType, location, salary, category,
                tags, url, description, postedAt, applyUrl, facts, time, firstSeen, postedBefore, text);
    }

    public ExternalJob seen(Instant first, Instant before) {
        return new ExternalJob(source, id, title, company, jobType, location, salary, category, tags, url, description,
                postedAt, applyUrl, facts, checkedAt, first, before, text);
    }
}
