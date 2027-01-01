package com.jobs.jobhub.listing;

import com.jobs.jobhub.model.SavedJob.Source;
import com.jobs.jobhub.repository.SourceCopyRepository;
import com.jobs.jobhub.source.ExternalJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

// Keeps the last good answer of each website. After a restart the server shows it at once instead of waiting for them.
@Service
public class SourceCopies {
    private static final Logger log = LoggerFactory.getLogger(SourceCopies.class);

    public record Copy(List<ExternalJob> jobs, Instant fetchedAt) {}
    // The public list leaves the full text out, but the page of one project needs it.
    private record Kept(ExternalJob job, String text) {}

    // Not the mapper of the API, which refuses long input from visitors.
    private final JsonMapper json = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES, DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
    private final SourceCopyRepository rows;

    public SourceCopies(SourceCopyRepository rows) {
        this.rows = rows;
    }

    public Map<Source, Copy> read() {
        var copies = new EnumMap<Source, Copy>(Source.class);
        for (var row : rows.findAll()) {
            try (var packed = new GZIPInputStream(new ByteArrayInputStream(row.getJobs()))) {
                var jobs = Arrays.stream(json.readValue(packed.readAllBytes(), Kept[].class))
                        .map(kept -> kept.job().withFacts(kept.job().facts(), kept.text())).toList();
                copies.put(row.getSource(), new Copy(jobs, row.getFetchedAt()));
            } catch (IOException | RuntimeException ex) {
                // A newer version can store its copies in another form.
                log.warn("The copy of {} is not readable: {}", row.getSource(), ex.getClass().getSimpleName());
            }
        }
        return copies;
    }

    public void save(Source source, List<ExternalJob> jobs, Instant fetchedAt) {
        try {
            var packed = new ByteArrayOutputStream();
            try (var out = new GZIPOutputStream(packed)) {
                out.write(json.writeValueAsBytes(jobs.stream().map(job -> new Kept(job, job.text())).toList()));
            }
            rows.save(new SourceCopy(source, fetchedAt, packed.toByteArray()));
        } catch (IOException | RuntimeException ex) {
            log.warn("The copy of {} was not saved: {}", source, ex.getClass().getSimpleName());
        }
    }
}
