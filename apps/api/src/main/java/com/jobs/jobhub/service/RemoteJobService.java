package com.jobs.jobhub.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;

@Service
public class RemoteJobService {
    static final String URL = "https://remotive.com/api/remote-jobs?limit=30";
    private final RestClient client;
    private final Clock clock;
    private Instant nextFetch = Instant.MIN;
    private Feed cached;

    public RemoteJobService() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(6));
        client = RestClient.builder().requestFactory(factory).build();
        clock = Clock.systemUTC();
    }

    RemoteJobService(RestClient client, Clock clock) {
        this.client = client;
        this.clock = clock;
    }

    public record RemoteJob(long id, String title, String company, String jobType,
                            String location, String salary, String category, List<String> tags,
                            String url) {}
    public record Feed(List<RemoteJob> jobs, Instant fetchedAt, boolean stale) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Response(List<Listing> jobs) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Listing(long id, String title, String company_name, String job_type,
                   String candidate_required_location, String salary, String category,
                   List<String> tags, String url) {}

    // Coalesce concurrent refreshes and keep the public API traffic independent of page views.
    public synchronized Feed getFeed() {
        Instant now = clock.instant();
        if (!now.isBefore(nextFetch)) {
            nextFetch = now.plus(Duration.ofMinutes(15));
            try {
                Response result = client.get().uri(URL).retrieve().body(Response.class);
                if (result != null && result.jobs() != null) {
                    var unique = new LinkedHashMap<Long, RemoteJob>();
                    for (Listing job : result.jobs()) {
                        if (job == null || job.id() <= 0 || !validUrl(job.url()) ||
                                job.title() == null || job.title().isBlank() ||
                                job.company_name() == null || job.company_name().isBlank()) continue;
                        var tags = job.tags() == null ? List.<String>of() : job.tags().stream()
                                .filter(tag -> tag != null && !tag.isBlank()).map(String::strip).distinct().toList();
                        unique.putIfAbsent(job.id(), new RemoteJob(job.id(), job.title(), job.company_name(),
                                job.job_type(), job.candidate_required_location(), job.salary(),
                                job.category(), tags, job.url()));
                    }
                    if (!unique.isEmpty() || result.jobs().isEmpty()) {
                        cached = new Feed(List.copyOf(unique.values()), now, false);
                        nextFetch = now.plus(Duration.ofHours(6));
                    }
                }
            } catch (RestClientException ex) {
                // A brief provider outage should not remove the most recent usable results.
            }
        }
        if (cached == null || !now.isBefore(cached.fetchedAt().plus(Duration.ofDays(1)))) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Remotive is unavailable");
        }
        return now.isBefore(cached.fetchedAt().plus(Duration.ofHours(6)))
                ? cached : new Feed(cached.jobs(), cached.fetchedAt(), true);
    }

    private static boolean validUrl(String value) {
        if (value == null) return false;
        try {
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme()) && "remotive.com".equalsIgnoreCase(uri.getHost())
                    && uri.getUserInfo() == null && uri.getPort() == -1
                    && uri.normalize().getPath().startsWith("/remote-jobs/");
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }
}
