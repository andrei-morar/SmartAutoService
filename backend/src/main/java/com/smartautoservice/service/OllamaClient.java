package com.smartautoservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.util.Map;

@Component
public class OllamaClient {

    private final RestClient restClient;
    private final String model;
    private final int contextLength;

    public OllamaClient(
            RestClient.Builder restClientBuilder,
            @Value("${app.ollama.base-url}") String baseUrl,
            @Value("${app.ollama.model}") String model,
            @Value("${app.ollama.context-length}") int contextLength) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
        this.model = model;
        this.contextLength = contextLength;
    }

    public OllamaResult generate(String prompt) {
        long start = System.nanoTime();
        JsonNode response = restClient.post()
                .uri("/api/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "model", model,
                        "prompt", prompt,
                        "stream", false,
                        "options", Map.of("num_ctx", contextLength)))
                .retrieve()
                .body(JsonNode.class);
        long elapsedMillis = (System.nanoTime() - start) / 1_000_000;

        if (response == null || !response.hasNonNull("response")) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Ollama returned an empty response");
        }
        return new OllamaResult(
                response.path("response").asText(),
                response.path("prompt_eval_count").asLong(0),
                response.path("eval_count").asLong(0),
                elapsedMillis);
    }

    public record OllamaResult(String text, long promptTokens, long generatedTokens, long latencyMillis) {
        public long totalTokens() {
            return promptTokens + generatedTokens;
        }
    }
}
