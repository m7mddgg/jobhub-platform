package com.jobs.jobhub.assistant;

import com.jobs.jobhub.assistant.AssistantService.Message;
import com.jobs.jobhub.assistant.JobFinder.Kind;
import com.jobs.jobhub.model.SavedJob.Source;
import com.jobs.jobhub.service.RemoteJobService;
import com.jobs.jobhub.source.ExternalJob;
import com.jobs.jobhub.source.Facts;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AssistantServiceTest {
    private final ObjectMapper json = new ObjectMapper();
    private final List<JsonNode> requests = new ArrayList<>();
    private final List<String> keys = new ArrayList<>();
    private final ArrayDeque<String> answers = new ArrayDeque<>();
    private final ExternalJob java = job(Source.Freelancer, 1, "Java API", null, "java", "spring");
    private final ExternalJob script = job(Source.Jobicy, 2, "Store page", "Egypt, Jordan", "javascript");
    private final ExternalJob writer = job(Source.AiTrainer, 3, "Arabic Writer", null, "writing");
    private final ExternalJob abroad = job(Source.WeWorkRemotely, 4, "Java Developer", "USA Only", "java");
    private HttpServer server;
    private AssistantService assistant;

    private static ExternalJob job(Source source, long id, String title, String location, String... tags) {
        return new ExternalJob(source, id, title, "Client", "contract", location, "$20/hr", null, List.of(tags),
                "https://example.org/" + id, null, null);
    }

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            keys.add(exchange.getRequestHeaders().getFirst("Authorization"));
            requests.add(json.readTree(exchange.getRequestBody().readAllBytes()));
            String answer = answers.remove();
            byte[] body = answer.getBytes(UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(answer.startsWith("{") ? 200 : 429, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        var remote = mock(RemoteJobService.class);
        when(remote.getFeed()).thenReturn(new RemoteJobService.Feed(List.of(java, script, writer, abroad), Instant.now(), false, List.of()));
        String url = "http://localhost:" + server.getAddress().getPort() + "/chat";
        var settings = Map.of("JOBHUB_AI_URL", url, "JOBHUB_AI_KEY", "hidden-key", "JOBHUB_AI_MODEL", "first, second", "JOBHUB_AI_EFFORT", "low",
                "JOBHUB_AI_URL_2", url, "JOBHUB_AI_KEY_2", "spare-key", "JOBHUB_AI_MODEL_2", "spare");
        assistant = new AssistantService(new ChatModel(settings::get), remote, json);
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private static String text(String text) {
        return "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"" + text + "\"}}]}";
    }

    private static String search(String arguments) {
        return "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":null,\"extra\":\"keep\",\"tool_calls\":[{\"id\":\"c1\","
                + "\"type\":\"function\",\"function\":{\"name\":\"search_jobs\",\"arguments\":\"" + arguments.replace("\"", "\\\"") + "\"}}]}}]}";
    }

    private static List<Message> ask(String text) {
        return List.of(new Message(true, text, List.of()));
    }

    @Test
    void searchesTheFeedAndShowsOnlyRealJobs() {
        answers.add(search("{\"words\":[\"java\"]}"));
        answers.add(text("**Good news**\\n1. [1] fits your Spring work\\n- [9] is made up\\nTell me your rate"));
        var parts = assistant.answer(ask("I write Java"), false);
        assertEquals(3, parts.size());
        assertEquals("Good news", parts.get(0).text());
        assertEquals("fits your Spring work", parts.get(1).text());
        assertSame(java, parts.get(1).job());
        assertEquals("is made up\nTell me your rate", parts.get(2).text());
        assertNull(parts.get(2).job());

        var second = requests.get(1).path("messages");
        assertEquals("c1", second.path(2).path("tool_calls").path(0).path("id").asString());
        assertTrue(second.path(2).path("extra").isMissingNode());
        assertEquals("low", requests.get(1).path("reasoning_effort").asString());
        String found = second.path(3).path("content").asString();
        // "java" is not "javascript", and a job for the USA only is not for a visitor in Egypt.
        assertTrue(found.startsWith("[1] Java API") && !found.contains("Store page") && !found.contains("Developer"), found);
    }

    @Test
    void remembersTheNumbersOfJobsThatWereShown() {
        answers.add(text("[2] asks for more experience"));
        var parts = assistant.answer(List.of(new Message(true, "jobs?", List.of()),
                new Message(false, "Two jobs", List.of("Freelancer/1", "AiTrainer/3", "AiTrainer/999")),
                new Message(true, "the second one?", List.of())), false);
        assertSame(writer, parts.get(0).job());
        String rules = requests.get(0).path("messages").path(0).path("content").asString();
        assertTrue(rules.contains("[1] Java API") && rules.contains("[2] Arabic Writer") && !rules.contains("[3] A"));
    }

    @Test
    void triesTheNextModelAndStopsSearchingInTheEnd() {
        answers.add("busy");
        for (int i = 0; i < 3; i++) answers.add(search("{\"words\":[\"cobol\"]}"));
        answers.add(text("Nothing fits"));
        assertEquals("Nothing fits", assistant.answer(ask("cobol"), false).get(0).text());
        assertEquals("first", requests.get(0).path("model").asString());
        assertEquals("second", requests.get(1).path("model").asString());
        assertEquals("none", requests.get(requests.size() - 1).path("tool_choice").asString());
        assertTrue(requests.get(3).path("messages").path(3).path("content").asString().startsWith("No open jobs match"));
    }

    @Test
    void reportsAnOutageAndAnEmptyAnswer() {
        answers.addAll(List.of("busy", "busy", "busy"));
        assertEquals(503, assertThrows(ResponseStatusException.class, () -> assistant.answer(ask("hi"), false)).getStatusCode().value());
        answers.addAll(List.of(text("  "), text(""), text("")));
        assertThrows(ResponseStatusException.class, () -> assistant.answer(ask("hi"), false));
        answers.add(text("Hello"));
        assertEquals("Hello", assistant.answer(ask("hi"), false).get(0).text());
    }

    @Test
    void asksTheSecondProviderWithItsOwnKey() {
        answers.addAll(List.of("busy", "busy", text("Hello")));
        assertEquals("Hello", assistant.answer(ask("hi"), false).get(0).text());
        assertEquals(List.of("Bearer hidden-key", "Bearer hidden-key", "Bearer spare-key"), keys);
        assertTrue(requests.get(2).path("reasoning_effort").isMissingNode());
        assertFalse(new ChatModel(Map.of("JOBHUB_AI_KEY", "a-key", "JOBHUB_AI_MODEL", "a-model")::get).enabled());
    }

    @Test
    void aGuestGetsJobsInsteadOfAQuestion() {
        answers.add(text("Which language do you know?"));
        answers.add(search("{\"words\":[\"java\"]}"));
        answers.add(text("[1] fits"));
        assertSame(java, assistant.answer(ask("I can program"), true).get(0).job());
        String rules = requests.get(0).path("messages").path(0).path("content").asString();
        assertTrue(rules.contains("Never ask a question") && !rules.contains("ask one short question") && !rules.contains("by the hour?"));
        assertFalse(rules.contains("%s"));

        // A question about something else is refused once more, not searched for ever.
        answers.addAll(List.of(text("I only help with work"), text("I only help with work")));
        assertEquals("I only help with work", assistant.answer(ask("Write a poem"), true).get(0).text());
    }

    @Test
    void answersInTheLanguageOfTheLastMessage() {
        answers.add(text("Hello"));
        assistant.answer(List.of(new Message(true, "عايز شغل", List.of()), new Message(false, "بتعرف إيه؟", List.of()), new Message(true, "I know React", List.of())), false);
        answers.add(text("أهلا"));
        assistant.answer(List.of(new Message(true, "I know React", List.of()), new Message(false, "Which level?", List.of()), new Message(true, "مبتدئ في React", List.of())), false);
        String english = requests.get(0).path("messages").get(0).path("content").asString();
        String arabic = requests.get(1).path("messages").get(0).path("content").asString();
        assertTrue(english.contains("an English message gets an English answer") && !english.contains("لقيتلك"));
        assertTrue(arabic.contains("The visitor writes Arabic") && arabic.contains("لقيتلك"));
    }

    @Test
    void keepsJobsForExpertsAwayFromBeginners() {
        var jobs = new ArrayList<ExternalJob>();
        for (int i = 1; i < 4; i++) jobs.add(job(Source.Freelancer, i, "React page " + i, null, "react"));
        var facts = new Facts(null, null, null, null, false, null, false, null, null, false,
                "We're looking for engineers who have owned a production system.", "Not for you if your work is mainly frontend.", null, null, null, null, false, false);
        var hard = job(Source.AiTrainer, 9, "React engineer", null, "react").withFacts(facts, "");
        jobs.add(0, hard);
        assertTrue(JobFinder.experienced(hard));
        assertFalse(JobFinder.find(jobs, List.of("react"), Kind.ANY, "Egypt", List.of("English", "Arabic"), true, 8).contains(hard));
        assertTrue(JobFinder.find(jobs, List.of("react"), Kind.ANY, "Egypt", List.of("English", "Arabic"), false, 8).contains(hard));
        assertTrue(JobFinder.find(jobs.subList(0, 2), List.of("react"), Kind.ANY, "Egypt", List.of("English", "Arabic"), true, 8).contains(hard));
    }

    @Test
    void leavesOutJobsInLanguagesThatTheVisitorDoesNotSpeak() {
        var danish = spoken(1, "Danish Transcriber", "Danish");
        var egyptian = spoken(2, "Conversation Partner", "Egyptian Arabic");
        var writing = job(Source.AiTrainer, 3, "Writer", null, "writing");
        var jobs = List.of(danish, writing, egyptian);
        var arabic = List.of("English", "Arabic");
        assertEquals(List.of(egyptian, writing), JobFinder.find(jobs, List.of(), Kind.AI_TRAINING, "Egypt", arabic, true, 8));
        assertTrue(JobFinder.find(jobs, List.of(), Kind.ANY, "Egypt", List.of("English", "danish"), true, 8).contains(danish));
    }

    private static ExternalJob spoken(long id, String title, String language) {
        return job(Source.AiTrainer, id, title, null, "audio").withFacts(new Facts(null, null, null, null, false, null, false, null,
                null, false, null, null, null, language, null, null, false, false), "");
    }

    @Test
    void ranksTitlesFirstAndRespectsKindAndCountry() {
        var all = List.of(script, writer, java, abroad);
        assertEquals(List.of(java), JobFinder.find(all, List.of("Java"), Kind.ANY, "Egypt", List.of("English", "Arabic"), false, 5));
        assertEquals(List.of(java, abroad), JobFinder.find(all, List.of("java"), Kind.ANY, "USA", List.of("English", "Arabic"), false, 5));
        assertEquals(List.of(writer), JobFinder.find(all, List.of(), Kind.AI_TRAINING, "Egypt", List.of("English", "Arabic"), false, 5));
        assertEquals(List.of(writer), JobFinder.find(all, List.of("write", "writer", "C++ ("), Kind.ANY, "Egypt", List.of("English", "Arabic"), false, 5));
        var senior = job(Source.Jobicy, 6, "Senior Java Lead", null, "java");
        assertEquals(List.of(senior, java), JobFinder.find(List.of(senior, java), List.of("java"), Kind.ANY, "Egypt", List.of("English", "Arabic"), false, 5));
        assertEquals(List.of(java, senior), JobFinder.find(List.of(senior, java), List.of("java"), Kind.ANY, "Egypt", List.of("English", "Arabic"), true, 5));
        assertFalse(JobFinder.openTo(job(Source.Jobicy, 5, "Singer (Europe)", "Worldwide"), "Egypt"));
    }

    @Test
    void readsOtherWaysToNameAJob() {
        var jobs = List.of(java, script, writer);
        var parts = AssistantService.finish("【1، 3】 both fit\\nJava API again\\nThe Arabic Writer one pays well".replace("\\n", "\n"), jobs);
        assertSame(java, parts.get(0).job());
        assertSame(writer, parts.get(1).job());
        assertEquals("", parts.get(1).text());
        assertEquals("Java API again\nThe Arabic Writer one pays well", parts.get(2).text());
        assertSame(writer, AssistantService.finish("Arabic Writer suits you", jobs).get(0).job());
        var marked = AssistantService.finish("Look at this one 【2†source】", jobs).get(0);
        assertSame(script, marked.job());
        assertEquals("Look at this one", marked.text());
        assertFalse(marked.experienced());
        var expert = job(Source.AiTrainer, 7, "Frontend Engineer Expert", null, "react");
        var card = AssistantService.finish("[1] Frontend Engineer – محتاج React", List.of(expert)).get(0);
        assertEquals("محتاج React", card.text());
        assertTrue(card.experienced());
        assertEquals("React – good", AssistantService.finish("[1] React – good", List.of(expert)).get(0).text());
    }
}
