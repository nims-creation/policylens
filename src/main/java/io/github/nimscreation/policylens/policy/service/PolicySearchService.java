package io.github.nimscreation.policylens.policy.service;

import io.github.nimscreation.policylens.ai.ProviderRetry;
import io.github.nimscreation.policylens.policy.dto.PolicySearchHit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
public class PolicySearchService {

    private static final Logger LOG = LoggerFactory.getLogger(PolicySearchService.class);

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
                .doOnError(error -> logFailure("gemini-embedding", error))
                .flatMap(vector -> queryQdrant(policyVersionId, vector)
                        .doOnError(error -> logFailure("qdrant-query", error)))
                .map(candidates -> PolicyReranker.rank(question, candidates));
    }

    private static void logFailure(String operation, Throwable error) {
        LOG.warn("Policy retrieval failed operation={} category={}", operation, failureCategory(error));
    }

    static String failureCategory(Throwable error) {
        String category = error.getClass().getSimpleName();
        Throwable cause = error;
        for (int depth = 0; depth < 12 && cause != null; depth++, cause = cause.getCause()) {
            if (cause instanceof org.springframework.web.reactive.function.client.WebClientResponseException http)
                return "http-" + http.getStatusCode().value();
            if (cause instanceof java.net.UnknownHostException) return "dns";
            if (cause instanceof javax.net.ssl.SSLException) return "tls";
            if (cause instanceof java.net.SocketTimeoutException || cause instanceof java.util.concurrent.TimeoutException)
                return "timeout";
            category = cause.getClass().getSimpleName();
        }
        return category;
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

        return ProviderRetry.read(qdrant.post()
                .uri(QUERY_PATH)
                .bodyValue(request)
                .retrieve()
                .bodyToMono(QueryResponse.class)
                .switchIfEmpty(Mono.error(
                        new IllegalStateException("Qdrant returned an empty response")))
                .map(response -> toHits(response, policyVersionId)),
                Duration.ofSeconds(4), Duration.ofSeconds(10));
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