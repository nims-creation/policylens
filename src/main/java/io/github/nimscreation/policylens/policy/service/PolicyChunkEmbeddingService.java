package io.github.nimscreation.policylens.policy.service;

import io.github.nimscreation.policylens.ai.ProviderRetry;
import io.github.nimscreation.policylens.policy.dto.PolicyChunkResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Service
public class PolicyChunkEmbeddingService {

    private static final String MODEL = "models/gemini-embedding-2";
    private static final int VECTOR_SIZE = 3072;
    private static final int MAX_BATCH_SIZE = 8;

    private final WebClient client;

    public PolicyChunkEmbeddingService(
            WebClient.Builder builder,
            @Value("${spring.ai.google.genai.api-key}") String apiKey) {

        this.client = builder
                .baseUrl("https://generativelanguage.googleapis.com")
                .defaultHeader("x-goog-api-key", apiKey)
                .codecs(config -> config.defaultCodecs().maxInMemorySize(2 * 1024 * 1024))
                .build();
    }

    public Mono<List<EmbeddedChunk>> embedBatch(List<PolicyChunkResponse> chunks) {
        return embed(chunks, false);
    }

    Mono<List<EmbeddedChunk>> embedInteractive(List<PolicyChunkResponse> chunks) {
        return embed(chunks, true);
    }

    private Mono<List<EmbeddedChunk>> embed(List<PolicyChunkResponse> chunks, boolean interactive) {
        if (chunks.isEmpty()) {
            return Mono.just(List.of());
        }
        if (chunks.size() > MAX_BATCH_SIZE) {
            return Mono.error(new IllegalArgumentException(
                    "Send at most " + MAX_BATCH_SIZE + " policy chunks per batch"));
        }

        List<PolicyChunkResponse> batch = List.copyOf(chunks);
        List<EmbedRequest> requests = batch.stream()
                .map(this::toRequest)
                .toList();

        var call = client.post()
                .uri("/v1beta/models/gemini-embedding-2:batchEmbedContents")
                .bodyValue(new BatchRequest(requests))
                .retrieve()
                .bodyToMono(BatchResponse.class)
                .switchIfEmpty(Mono.error(
                        new IllegalStateException("Gemini returned an empty batch response")))
                .map(response -> pairWithChunks(batch, response));
        // Scheduled ingestion has its own persisted retry schedule.
        return interactive ? ProviderRetry.read(call, Duration.ofSeconds(18), Duration.ofSeconds(45))
                : call.timeout(Duration.ofSeconds(45));
    }

    private EmbedRequest toRequest(PolicyChunkResponse chunk) {
        String title = chunk.heading() == null || chunk.heading().isBlank()
                ? "none"
                : chunk.heading();

        String text = "title: " + title + " | text: " + chunk.text();
        return new EmbedRequest(MODEL, new Content(List.of(new Part(text))));
    }

    private List<EmbeddedChunk> pairWithChunks(
            List<PolicyChunkResponse> chunks, BatchResponse response) {

        if (response.embeddings() == null || response.embeddings().size() != chunks.size()) {
            throw new IllegalStateException("Embedding count does not match policy chunk count");
        }

        List<EmbeddedChunk> result = new ArrayList<>(chunks.size());
        for (int index = 0; index < chunks.size(); index++) {
            Embedding embedding = response.embeddings().get(index);
            List<Double> values = embedding == null ? null : embedding.values();

            if (values == null || values.size() != VECTOR_SIZE
                    || values.stream().anyMatch(value -> value == null || !Double.isFinite(value))) {
                throw new IllegalStateException(
                        "Invalid embedding for policy chunk " + chunks.get(index).chunkNumber());
            }

            result.add(new EmbeddedChunk(chunks.get(index), List.copyOf(values)));
        }

        return List.copyOf(result);
    }

    public record EmbeddedChunk(PolicyChunkResponse chunk, List<Double> vector) {}

    private record BatchRequest(List<EmbedRequest> requests) {}
    private record EmbedRequest(String model, Content content) {}
    private record Content(List<Part> parts) {}
    private record Part(String text) {}
    private record BatchResponse(List<Embedding> embeddings) {}
    private record Embedding(List<Double> values) {}
}