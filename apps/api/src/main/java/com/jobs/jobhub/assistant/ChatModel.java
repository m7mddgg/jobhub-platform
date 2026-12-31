package com.jobs.jobhub.assistant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

// Talks to any provider with an OpenAI-compatible chat address. When a model fails or reaches its limit, the next one
// answers. A second provider can stand by with the same settings and "_2" at the end of their names.
@Component
public class ChatModel {
    private static final Logger log = LoggerFactory.getLogger(ChatModel.class);

    private record Provider(String url, String key, List<String> models, String effort) {}

    private final List<Provider> providers;
    private final RestClient client;

    @Autowired
    public ChatModel(Environment settings) {
        this(settings::getProperty);
    }

    ChatModel(UnaryOperator<String> settings) {
        this.providers = Stream.of("", "_2").map(number -> provider(settings, number)).filter(Objects::nonNull).toList();
        var http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(5)).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(35));
        this.client = RestClient.builder().requestFactory(factory).build();
        log.info("The assistant is {}", enabled() ? "on with " + providers.stream().map(Provider::models).toList() : "off");
    }

    private static Provider provider(UnaryOperator<String> settings, String number) {
        UnaryOperator<String> read = name -> {
            String value = settings.apply("JOBHUB_AI_" + name + number);
            return value == null ? "" : value.strip();
        };
        String key = read.apply("KEY");
        if (key.isEmpty()) return null;
        String url = read.apply("URL");
        var models = Arrays.stream(read.apply("MODEL").split(",")).map(String::strip).filter(name -> !name.isEmpty()).toList();
        // A key is only sent to an address that was set for it.
        if (models.isEmpty() || !url.matches("https://.+|http://localhost:.+")) {
            log.warn("JOBHUB_AI_KEY{} is not used, because its URL or MODEL is missing", number);
            return null;
        }
        return new Provider(url, key, models, read.apply("EFFORT"));
    }

    public boolean enabled() {
        return !providers.isEmpty();
    }

    // Returns the model's message, which holds a text or asks for a tool.
    public JsonNode answer(List<Object> messages, List<Object> tools, boolean mayUseTools) {
        for (var provider : providers) {
            for (String model : provider.models()) {
                var message = ask(provider, model, messages, tools, mayUseTools);
                if (message != null) return message;
            }
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The assistant is not available");
    }

    private JsonNode ask(Provider provider, String model, List<Object> messages, List<Object> tools, boolean mayUseTools) {
        var request = new HashMap<String, Object>(Map.of("model", model, "messages", messages, "tools", tools,
                "tool_choice", mayUseTools ? "auto" : "none", "max_tokens", 1500));
        // How long the model thinks before it answers. Not every model knows this setting.
        if (!provider.effort().isEmpty()) request.put("reasoning_effort", provider.effort());
        try {
            var answer = client.post().uri(provider.url()).contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", "Bearer " + provider.key()).body(request).retrieve().body(JsonNode.class);
            var message = answer == null ? null : answer.path("choices").path(0).path("message");
            // A model that used up its tokens while thinking sends neither a text nor a call.
            if (message != null && (!message.path("content").asString("").isBlank() || !message.path("tool_calls").isEmpty())) {
                return message;
            }
            log.warn("Model {} sent an empty answer", model);
        } catch (RestClientResponseException ex) {
            // The provider's own text can repeat the key or the visitor's words, so only the status is logged.
            log.warn("Model {} answered with status {}", model, ex.getStatusCode().value());
        } catch (RuntimeException ex) {
            log.warn("Model {} failed: {}", model, ex.getClass().getSimpleName());
        }
        return null;
    }
}
