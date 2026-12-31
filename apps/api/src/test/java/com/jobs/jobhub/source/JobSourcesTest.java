package com.jobs.jobhub.source;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class JobSourcesTest {
    private List<ExternalJob> read(JobSource source, String url, String body, MediaType type) {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(url)).andRespond(withSuccess(body.getBytes(java.nio.charset.StandardCharsets.UTF_8), type));
        var jobs = source.fetch(builder.build());
        server.verify();
        return jobs;
    }

    private String project(String id, String title, String link, String description) {
        return "<item><title><![CDATA[ " + title + " ]]></title><link>" + link + "</link><description><![CDATA[ "
                + description + " ]]></description><pubDate>Thu, 31 Dec 2026 06:32:42 -0500</pubDate>"
                + "<guid isPermaLink=\"false\">" + id + "</guid><category domain=\"https://www.freelancer.com/jobs/\">"
                + "<![CDATA[ Android ]]></category><category><![CDATA[ PHP ]]></category>"
                + "<coop:keyword><![CDATA[ ignored ]]></coop:keyword></item>";
    }

    @Test
    void readsFreelancerProjects() {
        String link = "https://www.freelancer.com/projects/web-development/Restaurant.html";
        String feed = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><rss xmlns:coop=\"http://www.google.com/coop/namespace\" version=\"2.0\"><channel>"
                + project("Freelancer_project_40891239", "Restaurant Platform &ndash; N&#039;LINHA", link,
                    "Complete an app (web + Android)... (Budget: €750 - €1500 EUR, Jobs: Android, PHP)")
                + project("Freelancer_project_2", "Outside link", "https://www.freelancer.com.example.org/projects/2", "Text")
                + project("Unknown_3", "Unknown ID", link, "Text")
                + project("Freelancer_project_4", "Realistic Nude Sketch", link, "Pencil sketch")
                + project("Freelancer_project_5", "No budget", link, "Plain text")
                + "</channel></rss>";
        var jobs = read(new FreelancerSource(), FreelancerSource.URL, feed, MediaType.APPLICATION_XML);
        assertEquals(List.of(40891239L, 5L), jobs.stream().map(ExternalJob::id).toList());
        var first = jobs.get(0);
        assertEquals("Restaurant Platform – N'LINHA", first.title());
        assertEquals("€750 - €1500 EUR", first.salary());
        assertEquals("Complete an app (web + Android)...", first.description());
        assertEquals(List.of("Android", "PHP"), first.tags());
        assertEquals(Instant.parse("2026-12-31T11:32:42Z"), first.postedAt());
        assertNull(jobs.get(1).salary());
        assertEquals("Plain text", jobs.get(1).description());
    }

    @Test
    void refusesFeedsThatDeclareEntities() {
        String feed = "<!DOCTYPE rss [<!ENTITY file SYSTEM \"file:///etc/passwd\">]><rss><channel><item><title>&file;</title></item></channel></rss>";
        assertThrows(IllegalStateException.class,
                () -> read(new FreelancerSource(), FreelancerSource.URL, feed, MediaType.APPLICATION_XML));
    }

    @Test
    void keepsOnlyContractsFromWeWorkRemotely() {
        String item = "<item><title>Native Camp: Online English Teacher</title><region>Anywhere in the World</region>"
                + "<category>All Other Remote</category><type>%s</type><skills>English, Teaching, and Customer Service</skills>"
                + "<pubDate>Wed, 30 Dec 2026 12:05:00 +0000</pubDate><guid>https://weworkremotely.com/remote-jobs/%s</guid>"
                + "<link>https://weworkremotely.com/remote-jobs/%s?utm_source=feed</link></item>";
        String feed = "<rss><channel>" + item.formatted("Contract", "teacher", "teacher")
                + item.formatted("Full-Time", "other", "other") + "</channel></rss>";
        var jobs = read(new WeWorkRemotelySource(), WeWorkRemotelySource.URL, feed, MediaType.APPLICATION_RSS_XML);
        assertEquals(1, jobs.size());
        var job = jobs.get(0);
        assertEquals("Online English Teacher", job.title());
        assertEquals("Native Camp", job.company());
        assertEquals(List.of("English", "Teaching", "Customer Service"), job.tags());
        assertEquals("https://weworkremotely.com/remote-jobs/teacher?utm_source=feed", job.url());
        assertEquals(WeWorkRemotelySource.idFor("https://weworkremotely.com/remote-jobs/teacher"), job.id());
        assertTrue(job.id() > 0 && job.id() < 1L << 53);
    }

    @Test
    void readsJobicyContracts() {
        String feed = """
                {"jobCount":2,"jobs":[
                  {"id":173753,"url":"https://jobicy.com/jobs/173753-ads-quality-rater","jobTitle":"Ads Rater &#8211; Thai",
                   "companyName":"Welo Global","jobIndustry":["QA & Testing"],"jobType":["Contract"],"jobGeo":"Thailand",
                   "jobExcerpt":"Review ads&hellip;","pubDate":"2026-12-31T07:00:37+00:00",
                   "salaryMin":6,"salaryMax":6,"salaryCurrency":"USD","salaryPeriod":"hourly"},
                  {"id":2,"url":"http://jobicy.com/jobs/2","jobTitle":"Unsafe link","companyName":"ABC"}
                ]}""";
        var jobs = read(new JobicySource(), JobicySource.URL, feed, MediaType.APPLICATION_JSON);
        assertEquals(1, jobs.size());
        assertEquals("Ads Rater – Thai", jobs.get(0).title());
        assertEquals("6 USD hourly", jobs.get(0).salary());
        assertEquals("Review ads…", jobs.get(0).description());
        assertEquals(Instant.parse("2026-12-31T07:00:37Z"), jobs.get(0).postedAt());
    }

    @Test
    void keepsOnlyContractsFromRemotive() {
        String feed = """
                {"jobs":[
                  {"id":1,"title":"Engineer","company_name":"ABC","url":"https://remotive.com/remote-jobs/dev/1",
                   "tags":[" Java ","Java",null],"job_type":"contract","publication_date":"2026-12-17T08:53:56"},
                  {"id":2,"title":"Employee","company_name":"ABC","url":"https://remotive.com/remote-jobs/dev/2","job_type":"full_time"},
                  {"id":3,"title":"Bad host","company_name":"ABC","url":"https://remotive.com.example.org/remote-jobs/3","job_type":"contract"}
                ]}""";
        var jobs = read(new RemotiveSource(), RemotiveSource.URL, feed, MediaType.APPLICATION_JSON);
        assertEquals(1, jobs.size());
        assertEquals(List.of("Java"), jobs.get(0).tags());
        assertEquals(Instant.parse("2026-12-17T08:53:56Z"), jobs.get(0).postedAt());
    }
}
