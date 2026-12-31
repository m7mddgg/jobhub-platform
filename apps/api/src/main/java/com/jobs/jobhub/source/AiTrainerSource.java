package com.jobs.jobhub.source;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.jobs.jobhub.model.SavedJob.Source;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.regex.Pattern;

// Open roles on micro1, Mercor, Turing, DataAnnotation and similar platforms.
// aitrainer.work collects them and publishes the list under CC BY 4.0. Every role must link to its url there.
// The Apply button uses apply_url, which opens the platform itself.
@Component
public class AiTrainerSource implements JobSource {
    static final String COUNTRY = "Egypt";
    static final String URL = "https://aitrainer.work/api/jobs.json?country=" + COUNTRY
            + "&seen_within_days=3&limit=500&compact=1&source=jobhub";
    // One busy platform should not push the others off the page.
    static final int MAX_PER_PLATFORM = 40;
    private static final Pattern ANYWHERE = Pattern.compile("(?i)remote|worldwide|global|anywhere|international");

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Response(List<Item> jobs) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Item(String id, String url, String apply_url, String title, String company, String platform, String pay_text,
                String pay_model, String employment_type, String domain, List<String> required_skills,
                List<String> search_tags, List<String> geographic_restrictions, List<String> eligible_countries,
                OffsetDateTime first_seen) {}

    public Source source() { return Source.AiTrainer; }
    // The website asks for one or two reads a day.
    public Duration refreshEvery() { return Duration.ofHours(12); }

    public List<ExternalJob> fetch(RestClient client) {
        var response = client.get().uri(URL).retrieve().body(Response.class);
        if (response == null || response.jobs() == null) throw new IllegalStateException("Empty feed");
        var jobs = new ArrayList<ExternalJob>();
        var perPlatform = new HashMap<String, Integer>();
        for (var item : response.jobs()) {
            String title = FeedTools.plainText(item.title());
            String company = FeedTools.plainText(item.company());
            if (company.isBlank()) company = FeedTools.plainText(item.platform());
            var countries = countries(item);
            if (item.id() == null || title.isBlank() || company.isBlank()
                    || !(countries.isEmpty() || countries.contains(COUNTRY))
                    || !FeedTools.safeLink(item.url(), "aitrainer.work", "/jobs/")
                    || perPlatform.merge(company, 1, Integer::sum) > MAX_PER_PLATFORM) continue;
            var skills = clean(item.required_skills());
            jobs.add(new ExternalJob(source(), FeedTools.idFor(item.id()), title, company,
                    item.employment_type() != null ? item.employment_type() : item.pay_model(),
                    countries.isEmpty() ? null : String.join(", ", countries), item.pay_text(), item.domain(),
                    skills.isEmpty() ? clean(item.search_tags()) : skills, item.url(), null,
                    item.first_seen() == null ? null : item.first_seen().toInstant(),
                    FeedTools.safeLink(item.apply_url()) ? item.apply_url() : null));
        }
        return jobs;
    }

    // ["Remote"] is open to everyone, while ["Remote", "United States"] is not.
    private static List<String> countries(Item item) {
        var values = new ArrayList<>(clean(item.geographic_restrictions()));
        values.addAll(clean(item.eligible_countries()));
        return values.stream().filter(value -> !ANYWHERE.matcher(value).matches()).distinct().toList();
    }

    private static List<String> clean(List<String> values) {
        return values == null ? List.of() : FeedTools.clean(values.stream());
    }
}
