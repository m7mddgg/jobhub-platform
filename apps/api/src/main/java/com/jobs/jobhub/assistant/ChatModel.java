package com.jobs.jobhub.assistant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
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

// Talks to any provider with an OpenAI-compatible chat address. When one model fails, the next one on the list answers.
@Component
public class ChatModel {
    private static final Logger log = LoggerFactory.getLogger(ChatModel.class);

    private final String url;
    private final String key;
    private final List<String> models;
    private final String effort;
    private final RestClient client;

    public ChatModel(@Value("${JOBHUB_AI_URL:https://openrouter.ai/api/v1/chat/completions}") String url,
                     @Value("${JOBHUB_AI_KEY:}") String key, @Value("${JOBHUB_AI_MODEL:}") String models,
                     @Value("${JOBHUB_AI_EFFORT:}") String effort) {
        this.url = url.strip();
        this.key = key.strip();
        this.models = Arrays.stream(models.split(",")).map(String::strip).filter(name -> !name.isEmpty()).toList();
        this.effort = effort.strip();
        var http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(5)).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(35));
        this.client = RestClient.builder().requestFactory(factory).build();
        if (enabled()) log.info("The assistant is on with {}", this.models);
        else log.info("The assistant is off: {} is not set", this.key.isEmpty() ? "JOBHUB_AI_KEY"
                : this.models.isEmpty() ? "JOBHUB_AI_MODEL" : "a valid JOBHUB_AI_URL");
    }

    public boolean enabled() {
        return !key.isEmpty() && !models.isEmpty() && url.matches("https://.+|http://localhost:.+");
    }

    // Returns the model's message, which holds a text or asks for a tool.
    public JsonNode answer(List<Object> messages, List<Object> tools, boolean mayUseTools) {
        var request = new HashMap<String, Object>(Map.of("messages", messages, "tools", tools,
                "tool_choice", mayUseTools ? "auto" : "none", "max_tokens", 1500));
        // How long the model thinks before it answers. Not every model knows this setting.
        if (!effort.isEmpty()) request.put("reasoning_effort", effort);
        for (String model : models) {
            request.put("model", model);
            try {
                var answer = client.post().uri(url).contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + key)
                        .body(request).retrieve().body(JsonNode.class);
                var message = answer == null ? null : answer.path("choices").path(0).path("message");
                if (message != null && message.isObject()) return message;
                log.warn("Model {} sent no message", model);
            } catch (RestClientResponseException ex) {
                // The provider's own text can repeat the key or the visitor's words, so only the status is logged.
                log.warn("Model {} answered with status {}", model, ex.getStatusCode().value());
            } catch (RuntimeException ex) {
                log.warn("Model {} failed: {}", model, ex.getClass().getSimpleName());
            }
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The assistant is not available");
    }
}
