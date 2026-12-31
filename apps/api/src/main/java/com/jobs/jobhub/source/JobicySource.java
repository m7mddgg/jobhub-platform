package com.jobs.jobhub.source;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.jobs.jobhub.model.SavedJob.Source;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Component
public class JobicySource implements JobSource {
    static final String URL = "https://jobicy.com/api/jobs?type=contract&count=100";

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Response(List<Item> jobs) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Item(long id, String url, String jobTitle, String companyName, List<String> jobIndustry,
                String jobGeo, String jobExcerpt, OffsetDateTime pubDate, BigDecimal salaryMin,
                BigDecimal salaryMax, String salaryCurrency, String salaryPeriod) {}

    public Source source() { return Source.Jobicy; }
    public Duration refreshEvery() { return Duration.ofHours(2); }

    public List<ExternalJob> fetch(RestClient client) {
        var response = client.get().uri(URL).retrieve().body(Response.class);
        if (response == null || response.jobs() == null) throw new IllegalStateException("Empty feed");
        var jobs = new ArrayList<ExternalJob>();
        for (var item : response.jobs()) {
            String title = FeedTools.plainText(item.jobTitle());
            String company = FeedTools.plainText(item.companyName());
            if (item.id() <= 0 || title.isBlank() || company.isBlank()
                    || !FeedTools.safeLink(item.url(), "jobicy.com", "/jobs/")) continue;
            var fields = item.jobIndustry() == null ? List.<String>of() : FeedTools.clean(item.jobIndustry().stream());
            var pay = pay(item);
            jobs.add(new ExternalJob(source(), item.id(), title, company, "contract",
                    FeedTools.plainText(item.jobGeo()), pay == null ? null : pay.payText(), fields.isEmpty() ? null : fields.get(0),
                    fields, item.url(), FeedTools.plainText(item.jobExcerpt()),
                    item.pubDate() == null ? null : item.pubDate().toInstant()).withFacts(pay, null));
        }
        return jobs;
    }

    private static Facts pay(Item item) {
        var min = item.salaryMin() != null ? item.salaryMin() : item.salaryMax();
        var max = item.salaryMax() != null ? item.salaryMax() : min;
        if (max == null) return null;
        String period = item.salaryPeriod() == null ? "" : item.salaryPeriod().toLowerCase();
        return Facts.ofPay(min, max, item.salaryCurrency() == null || item.salaryCurrency().isBlank() ? null : item.salaryCurrency(),
                switch (period) {
                    case "hourly" -> "hour";
                    case "weekly" -> "week";
                    case "monthly" -> "month";
                    case "yearly", "annual", "annually" -> "year";
                    default -> null;
                });
    }
}
