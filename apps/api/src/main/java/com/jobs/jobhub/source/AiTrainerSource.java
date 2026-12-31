package com.jobs.jobhub.source;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.jobs.jobhub.model.SavedJob.Source;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

// Open roles on micro1, Mercor, Turing, DataAnnotation and similar platforms.
// aitrainer.work collects them and publishes the list under CC BY 4.0. Every role must link to its url there.
// The Apply button uses apply_url, which opens the platform itself.
@Component
public class AiTrainerSource implements JobSource {
    static final String COUNTRY = "Egypt";
    static final String URL = "https://aitrainer.work/api/jobs.json?country=" + COUNTRY
            + "&seen_within_days=3&limit=500&source=jobhub";
    // One busy platform should not push the others off the page.
    static final int MAX_PER_PLATFORM = 40;
    // The website lists some jobs for Egypt although their text names other countries. A few of them stay, marked.
    static final int MAX_ELSEWHERE = 10;
    private static final Map<String, String> UNITS = Map.of("per_hour", "hour", "per_task", "task", "per_submission", "task",
            "per_project", "project", "per_audio_hour", "recorded_hour");
    private static final Pattern ANYWHERE = Pattern.compile("(?i)remote|worldwide|global|anywhere|international");

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Response(List<Item> jobs) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Item(String id, String url, String apply_url, String title, String company, String platform, String pay_text,
                String pay_model, String employment_type, String domain, List<String> required_skills, String description, String pay_rate_unit,
                BigDecimal pay_min, BigDecimal pay_max, List<String> languages, String min_degree, Integer fact_weekly_hours_min,
                Integer fact_weekly_hours_max, OffsetDateTime last_seen,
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
                    || !FeedTools.safeLink(item.url(), "aitrainer.work", "/jobs/")) continue;
            String apply = FeedTools.safeLink(item.apply_url()) ? item.apply_url() : null;
            String text = item.description() == null ? "" : item.description();
            var facts = FactReader.read(title, text, pay(item), clean(item.languages()), item.min_degree(), hours(item), apply);
            boolean elsewhere = facts.placeNote() != null;
            if (perPlatform.merge(company + elsewhere, 1, Integer::sum) > (elsewhere ? MAX_ELSEWHERE : MAX_PER_PLATFORM)) continue;
            var skills = clean(item.required_skills());
            var lines = FactReader.sentences(text);
            jobs.add(new ExternalJob(source(), FeedTools.idFor(item.id()), title, company, type(item, facts),
                    countries.isEmpty() ? null : String.join(", ", countries),
                    facts.payMax() == null ? item.pay_text() : facts.payText(), item.domain(),
                    skills.isEmpty() ? clean(item.search_tags()) : skills, item.url(), null,
                    item.first_seen() == null ? null : item.first_seen().toInstant(), apply, facts,
                    item.last_seen() == null ? null : item.last_seen().toInstant(), null, null, String.join("\n", lines)));
        }
        return jobs;
    }

    private static FactReader.Pay pay(Item item) {
        if (item.pay_text() == null || item.pay_max() == null || item.pay_max().signum() <= 0) return null;
        // "Up to $125" arrives as 0 to 125.
        var min = item.pay_min() == null || item.pay_min().signum() <= 0 ? null : item.pay_min();
        return new FactReader.Pay(min, item.pay_max(), UNITS.get(item.pay_rate_unit() == null ? "" : item.pay_rate_unit()));
    }

    private static String hours(Item item) {
        Integer min = item.fact_weekly_hours_min(), max = item.fact_weekly_hours_max();
        if (min == null) return max == null ? null : String.valueOf(max);
        return max == null || max.equals(min) ? String.valueOf(min) : min + "-" + max;
    }

    private static String type(Item item, Facts facts) {
        if (facts.paidPerTask()) return "per_task";
        if (item.employment_type() != null) return item.employment_type();
        // Without a pay, "hourly" is only the website's default.
        if (facts.payUnit() == null) return item.pay_text() == null ? null : item.pay_model();
        return "hour".equals(facts.payUnit()) ? "hourly" : "per_" + facts.payUnit();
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
