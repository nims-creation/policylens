package io.github.nimscreation.policylens.policy.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Component
public class PolicyCollection {
    private final WebClient qdrant;

    public PolicyCollection(WebClient.Builder builder,
            @Value("${policylens.qdrant.base-url:http://127.0.0.1:6333}") String url) {
        qdrant = builder.baseUrl(url).build();
    }

    public void ensure() {
        String path = "/collections/policy_chunks_v1";
        var deadline = Duration.ofSeconds(10);
        var config = qdrant.get().uri(path).exchangeToMono(r -> r.statusCode().value() == 404 ?
                r.releaseBody().then(Mono.empty()) : r.statusCode().isError() ? r.createError() : r.bodyToMono(JsonNode.class))
                .block(deadline);
        if (config == null) {
            qdrant.put().uri(path).bodyValue(Map.of("vectors", Map.of("size",3072,"distance","Cosine")))
                    .retrieve().toBodilessEntity().block(deadline);
        } else {
            var vectors = config.at("/result/config/params/vectors");
            if (vectors.path("size").asInt() != 3072 || !vectors.path("distance").asText().equalsIgnoreCase("Cosine")) {
                throw new IllegalStateException("Existing Qdrant collection requires 3072 dimensions and Cosine distance");
            }
        }
    }
}
