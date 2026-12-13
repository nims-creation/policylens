package io.github.nimscreation.policylens.policy.service;

import io.github.nimscreation.policylens.ai.ProviderRetry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;

@Service
public class PolicyQuestionEmbeddingService {

    private static final int VECTOR_SIZE = 3072;
    private static final String MODEL_PATH = "/v1beta/models/gemini-embedding-2:embedContent";

    private final WebClient client;

    public PolicyQuestionEmbeddingService(
            WebClient.Builder builder,
            @Value("${spring.ai.google.genai.api-key}") String apiKey) {

        this.client = builder
                .baseUrl("https://generativelanguage.googleapis.com")
                .defaultHeader("x-goog-api-key", apiKey)
                .build();
    }

    public Mono<List<Double>> embedQuestion(String question) {
        if (question == null || question.isBlank()) {
            return Mono.error(new IllegalArgumentException("Policy question is required"));
        }

        String text = "task: question answering | query: " + question.strip();
        var request = new EmbedRequest(new Content(List.of(new Part(text))));

        return ProviderRetry.read(client.post()
                .uri(MODEL_PATH)
                .bodyValue(request)
                .retrieve()
                .bodyToMono(EmbedResponse.class)
                .switchIfEmpty(Mono.error(
                        new IllegalStateException("Gemini returned an empty response")))
                .map(this::validatedVector),
                Duration.ofSeconds(12), Duration.ofSeconds(30));
    }

    private List<Double> validatedVector(EmbedResponse response) {
        if (response.embedding() == null || response.embedding().values() == null) {
            throw new IllegalStateException("Gemini response is missing embedding.values");
        }

        List<Double> values = response.embedding().values();
        if (values.size() != VECTOR_SIZE) {
            throw new IllegalStateException(
                    "Expected " + VECTOR_SIZE + " embedding values, received " + values.size());
        }

        if (values.stream().anyMatch(value -> value == null || !Double.isFinite(value))) {
            throw new IllegalStateException("Gemini returned an invalid embedding value");
        }

        return List.copyOf(values);
    }

    private record EmbedRequest(Content content) {}
    private record Content(List<Part> parts) {}
    private record Part(String text) {}
    private record EmbedResponse(Embedding embedding) {}
    private record Embedding(List<Double> values) {}
}