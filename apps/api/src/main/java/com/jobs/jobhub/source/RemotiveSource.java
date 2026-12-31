package com.jobs.jobhub.source;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.jobs.jobhub.model.SavedJob.Source;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Component
public class RemotiveSource implements JobSource {
    static final String URL = "https://remotive.com/api/remote-jobs?limit=100";

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Response(List<Item> jobs) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Item(long id, String title, String company_name, String job_type, LocalDateTime publication_date,
                String candidate_required_location, String salary, String category, List<String> tags, String url) {}

    public Source source() { return Source.Remotive; }
    // Remotive asks for four requests a day at most.
    public Duration refreshEvery() { return Duration.ofHours(6); }

    public List<ExternalJob> fetch(RestClient client) {
        var response = client.get().uri(URL).retrieve().body(Response.class);
        if (response == null || response.jobs() == null) throw new IllegalStateException("Empty feed");
        var jobs = new ArrayList<ExternalJob>();
        for (var item : response.jobs()) {
            String title = FeedTools.plainText(item.title());
            String company = FeedTools.plainText(item.company_name());
            if (item.id() <= 0 || title.isBlank() || company.isBlank() || item.job_type() == null
                    || !item.job_type().matches("contract|freelance")
                    || !FeedTools.safeLink(item.url(), "remotive.com", "/remote-jobs/")) continue;
            var tags = item.tags() == null ? List.<String>of() : FeedTools.clean(item.tags().stream());
            jobs.add(new ExternalJob(source(), item.id(), title, company, item.job_type(),
                    item.candidate_required_location(), item.salary(), item.category(), tags, item.url(), null,
                    item.publication_date() == null ? null : item.publication_date().toInstant(ZoneOffset.UTC)));
        }
        return jobs;
    }
}
