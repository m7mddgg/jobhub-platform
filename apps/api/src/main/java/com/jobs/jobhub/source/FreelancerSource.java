package com.jobs.jobhub.source;

import com.jobs.jobhub.model.SavedJob.Source;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Component
public class FreelancerSource implements JobSource {
    static final String URL = "https://www.freelancer.com/rss.xml";
    private static final Pattern ID = Pattern.compile("Freelancer_project_(\\d{1,15})");
    // Example ending: "... (Budget: $30 - $250 USD, Jobs: Java, SQL)"
    private static final Pattern BUDGET = Pattern.compile("^(.*)\\(Budget: ([^()]*?)(?:, Jobs: .*)?\\)$");
    private static final Pattern ADULT = Pattern.compile("(?i)\\b(nude|nudes|nudity|nsfw|porn\\w*|erotic\\w*|onlyfans|adult content)\\b");

    public Source source() { return Source.Freelancer; }
    public Duration refreshEvery() { return Duration.ofMinutes(15); }
    public boolean keepsRecent() { return true; }

    public List<ExternalJob> fetch(RestClient client) {
        var jobs = new ArrayList<ExternalJob>();
        for (var item : FeedTools.readRss(client, URL)) {
            var id = ID.matcher(item.get("guid"));
            String title = item.get("title");
            String details = item.get("description");
            String link = item.get("link");
            if (!id.matches() || title.isBlank() || ADULT.matcher(title + " " + details).find()
                    || !FeedTools.safeLink(link, "www.freelancer.com", "/projects/")) continue;
            var budget = BUDGET.matcher(details);
            boolean hasBudget = budget.matches();
            var skills = FeedTools.clean(item.all("category").stream());
            jobs.add(new ExternalJob(source(), Long.parseLong(id.group(1)), title, "Freelancer.com client",
                    "freelance", null, hasBudget ? budget.group(2) : null,
                    skills.isEmpty() ? null : skills.get(0), skills, link,
                    hasBudget ? budget.group(1).strip() : details, item.published()));
        }
        return jobs;
    }
}
