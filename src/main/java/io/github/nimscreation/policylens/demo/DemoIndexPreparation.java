package io.github.nimscreation.policylens.demo;

import io.github.nimscreation.policylens.policy.service.PolicyCollection;
import io.github.nimscreation.policylens.policy.service.PolicyPageIndexService;
import java.time.Duration;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Profile("prepare-demo")
public class DemoIndexPreparation implements ApplicationRunner {
    private final JdbcTemplate db;
    private final PolicyPageIndexService index;
    private final PolicyCollection collection;
    private final ConfigurableApplicationContext context;

    public DemoIndexPreparation(JdbcTemplate db, PolicyPageIndexService index, PolicyCollection collection,
            ConfigurableApplicationContext context) {
        this.db = db;
        this.index = index;
        this.collection = collection;
        this.context = context;
    }

    public void run(ApplicationArguments args) {
        collection.ensure();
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
