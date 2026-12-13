package io.github.nimscreation.policylens.policy.service;

import io.github.nimscreation.policylens.policy.dto.PolicyChunkResponse;
import io.github.nimscreation.policylens.policy.dto.PolicyPageIndexResponse;
import io.github.nimscreation.policylens.policy.dto.PolicyPageResponse;
import io.github.nimscreation.policylens.policy.service.PolicyChunkEmbeddingService.EmbeddedChunk;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PolicyPageIndexService {

    private static final Map<Integer, UUID> DEMO_PAGE_12_IDS = Map.of(
            2, UUID.fromString("04bf2f90-a252-49bc-8c3e-cddd36ad4bc1"),
            3, UUID.fromString("b68bb9db-7d8f-4476-b67e-4970546dbd90"),
            4, UUID.fromString("8e562d44-fdbb-42a3-9fe7-35e389965aa8")
    );

    private final PolicyPageService pageService;
    private final PolicyPageChunker chunker;
    private final PolicyChunkEmbeddingService embeddingService;
    private final WebClient qdrant;

    public PolicyPageIndexService(
            PolicyPageService pageService,
            PolicyPageChunker chunker,
            PolicyChunkEmbeddingService embeddingService,
            WebClient.Builder builder,
            @Value("${policylens.qdrant.base-url:http://127.0.0.1:6333}") String baseUrl) {

        this.pageService = pageService;
        this.chunker = chunker;
        this.embeddingService = embeddingService;
        this.qdrant = builder.baseUrl(baseUrl).build();
    }

    public Mono<PolicyPageIndexResponse> indexPage(long policyVersionId, int pageNumber) {
        return Mono.fromCallable(() -> pageService.findPage(policyVersionId, pageNumber)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Policy version or page not found")))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(this::index);
    }

    private Mono<PolicyPageIndexResponse> index(PolicyPageResponse page) {
        List<PolicyChunkResponse> chunks = chunker.split(page);
        if (chunks.isEmpty()) {
            return Mono.error(new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "Policy page has no extractable text"));
        }

        return Flux.fromIterable(chunks)
                .buffer(8)
                .concatMap(embeddingService::embedInteractive)
                .flatMapIterable(batch -> batch)
                .map(this::toPoint)
                .collectList()
                .flatMap(points -> upsert(points).thenReturn(new PolicyPageIndexResponse(
                        page.policyVersionId(),
                        page.versionReference(),
                        page.pageNumber(),
                        points.size())));
    }

    Mono<Void> indexBatch(List<PolicyChunkResponse> chunks) {
        return embeddingService.embedBatch(chunks)
                .flatMap(batch -> upsert(batch.stream().map(this::toPoint).toList()));
    }

    private Point toPoint(EmbeddedChunk embedded) {
        PolicyChunkResponse chunk = embedded.chunk();
        Payload payload = new Payload(
                chunk.policyVersionId(), chunk.versionReference(), chunk.pageNumber(),
                chunk.chunkNumber(), chunk.heading(), chunk.text(), "gemini-embedding-2");

        return new Point(pointId(chunk), embedded.vector(), payload);
    }

    private UUID pointId(PolicyChunkResponse chunk) {
        if (chunk.policyVersionId() == 3 && chunk.pageNumber() == 12
                && "HDFHLIP26058V082526".equals(chunk.versionReference())) {
            UUID existingId = DEMO_PAGE_12_IDS.get(chunk.chunkNumber());
            if (existingId != null) {
                return existingId;
            }
        }

        String key = "policy:%d:%s:page:%d:chunk:%d".formatted(
                chunk.policyVersionId(), chunk.versionReference(),
                chunk.pageNumber(), chunk.chunkNumber());
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    private Mono<Void> upsert(List<Point> points) {
        return qdrant.put()
                .uri("/collections/policy_chunks_v1/points?wait=true")
                .bodyValue(Map.of("points", points))
                .retrieve()
                .bodyToMono(WriteResponse.class)
                .filter(response -> response.result() != null
                        && "completed".equals(response.result().status()))
                .switchIfEmpty(Mono.error(
                        new IllegalStateException("Qdrant did not confirm the page write")))
                .timeout(Duration.ofSeconds(30))
                .then();
    }

    private record Point(UUID id, List<Double> vector, Payload payload) {}

    private record Payload(
            long policyVersionId, String versionReference, int pageNumber,
            int chunkNumber, String heading, String text, String embeddingModel
    ) {}

    private record WriteResponse(WriteResult result) {}
    private record WriteResult(String status) {}
}