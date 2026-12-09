package io.github.nimscreation.policylens.policy.service;

import io.github.nimscreation.policylens.policy.dto.PolicySearchHit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
public class PolicySearchService {

    private static final String QUERY_PATH =
            "/collections/policy_chunks_v1/points/query";

    private final PolicyQuestionEmbeddingService embeddingService;
    private final WebClient qdrant;

    public PolicySearchService(
            PolicyQuestionEmbeddingService embeddingService,
            WebClient.Builder builder,
            @Value("${policylens.qdrant.base-url:http://127.0.0.1:6333}") String baseUrl) {

        this.embeddingService = embeddingService;
        this.qdrant = builder.baseUrl(baseUrl).build();
    }

    public Mono<List<PolicySearchHit>> search(long policyVersionId, String question) {
        return embeddingService.embedQuestion(question)
                .flatMap(vector -> queryQdrant(policyVersionId, vector))
                .map(candidates -> PolicyReranker.rank(question, candidates));
    }

    private Mono<List<PolicySearchHit>> queryQdrant(
            long policyVersionId, List<Double> vector) {

        var versionCondition = Map.of(
                "key", "policyVersionId",
                "match", Map.of("value", policyVersionId)
        );

        var request = Map.of(
                "query", vector,
                "filter", Map.of("must", List.of(versionCondition)),
                "limit", 12,
                "with_payload", List.of(
                        "policyVersionId", "versionReference", "pageNumber",
                        "chunkNumber", "heading", "text"
                )
        );

        return qdrant.post()
                .uri(QUERY_PATH)
                .bodyValue(request)
                .retrieve()
                .bodyToMono(QueryResponse.class)
                .switchIfEmpty(Mono.error(
                        new IllegalStateException("Qdrant returned an empty response")))
                .map(response -> toHits(response, policyVersionId))
                .timeout(Duration.ofSeconds(10));
    }

    private List<PolicySearchHit> toHits(QueryResponse response, long expectedVersionId) {
        if (response.result() == null || response.result().points() == null) {
            throw new IllegalStateException("Qdrant response is missing result.points");
        }

        return response.result().points().stream()
                .map(point -> toHit(point, expectedVersionId))
                .toList();
    }

    private PolicySearchHit toHit(Point point, long expectedVersionId) {
        Payload payload = point.payload();
        if (payload == null || payload.policyVersionId() != expectedVersionId
                || payload.pageNumber() < 1 || payload.chunkNumber() < 1
                || payload.versionReference() == null || payload.versionReference().isBlank()
                || payload.text() == null || payload.text().isBlank()) {
            throw new IllegalStateException("Qdrant point has incomplete or mismatched evidence");
        }

        return new PolicySearchHit(
                point.score(), payload.policyVersionId(), payload.versionReference(),
                payload.pageNumber(), payload.chunkNumber(), payload.heading(), payload.text()
        );
    }

    private record QueryResponse(QueryResult result) {}
    private record QueryResult(List<Point> points) {}
    private record Point(double score, Payload payload) {}

    private record Payload(
            long policyVersionId,
            String versionReference,
            int pageNumber,
            int chunkNumber,
            String heading,
            String text
    ) {}
}