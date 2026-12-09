package io.github.nimscreation.policylens.demo;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.nimscreation.policylens.policy.service.PolicyPageIndexService;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Component
@Profile("prepare-demo")
public class DemoIndexPreparation implements ApplicationRunner {
    private final JdbcTemplate db;
    private final PolicyPageIndexService index;
    private final WebClient qdrant;
    private final ConfigurableApplicationContext context;

    public DemoIndexPreparation(JdbcTemplate db, PolicyPageIndexService index, WebClient.Builder builder,
            @Value("${policylens.qdrant.base-url}") String url, ConfigurableApplicationContext context) {
        this.db = db;
        this.index = index;
        this.qdrant = builder.baseUrl(url).build();
        this.context = context;
    }

    public void run(ApplicationArguments args) {
        String path = "/collections/policy_chunks_v1";
        var deadline = Duration.ofSeconds(30);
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
        Long id = db.queryForObject("""
                INSERT INTO policy_versions(insurer_name,product_name,version_reference,document_key)
                VALUES (?,?,?,?) ON CONFLICT(insurer_name,product_name,version_reference)
                DO UPDATE SET document_key=excluded.document_key RETURNING id
                """, Long.class, "HDFC ERGO General Insurance Company Limited","my:Optima Secure",
                "HDFHLIP26058V082526","policies/hdfc-ergo/optima-secure/HDFHLIP26058V082526/wording.pdf");
        index.indexPage(id, 12).block(Duration.ofMinutes(2));
        context.close();
    }
}
