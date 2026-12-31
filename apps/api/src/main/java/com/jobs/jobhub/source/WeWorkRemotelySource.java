package com.jobs.jobhub.source;

import com.jobs.jobhub.model.SavedJob.Source;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

@Component
public class WeWorkRemotelySource implements JobSource {
    static final String URL = "https://weworkremotely.com/remote-jobs.rss";

    public Source source() { return Source.WeWorkRemotely; }
    public Duration refreshEvery() { return Duration.ofHours(2); }

    public List<ExternalJob> fetch(RestClient client) {
        var jobs = new ArrayList<ExternalJob>();
        for (var item : FeedTools.readRss(client, URL)) {
            // Titles look like "Company: Position". Full-time jobs are left out.
            String[] title = item.get("title").split(": ", 2);
            String link = item.get("link");
            if (title.length < 2 || !item.get("type").toLowerCase().matches("contract|freelance")
                    || !FeedTools.safeLink(link, "weworkremotely.com", "/remote-jobs/")) continue;
            jobs.add(new ExternalJob(source(), idFor(item.get("guid")), title[1], title[0],
                    item.get("type"), item.get("region"), null, item.get("category"),
                    FeedTools.clean(Stream.of(item.get("skills").split(",\\s*(and\\s+)?"))), link, null, item.published()));
        }
        return jobs;
    }

    // The feed has no numeric IDs. 48 bits of the hash stay exact as a JavaScript number.
    static long idFor(String guid) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(guid.getBytes(StandardCharsets.UTF_8));
            return (ByteBuffer.wrap(hash).getLong() >>> 16) | 1;
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
