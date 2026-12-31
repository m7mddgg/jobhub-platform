package com.jobs.jobhub.source;

import com.jobs.jobhub.model.SavedJob.Source;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;

// One website that publishes its listings through an official feed or public API.
public interface JobSource {
    Source source();

    // How long a successful answer is reused before asking the website again.
    Duration refreshEvery();

    // Feeds that only publish the newest few items keep the previous ones for a day.
    default boolean keepsRecent() {
        return false;
    }

    List<ExternalJob> fetch(RestClient client);
}
