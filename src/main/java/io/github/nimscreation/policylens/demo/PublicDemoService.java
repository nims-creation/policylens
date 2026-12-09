package io.github.nimscreation.policylens.demo;

import io.github.nimscreation.policylens.claim.dto.*;
import io.github.nimscreation.policylens.claim.service.ClaimService;
import io.github.nimscreation.policylens.document.service.ClaimDocumentService;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("public-demo")
public class PublicDemoService {
    private final JdbcTemplate db;
    private final ClaimService claims;
    private final ClaimDocumentService documents;
    private final int visitorLimit;
    private final int aiLimit;

    public PublicDemoService(JdbcTemplate db, ClaimService claims, ClaimDocumentService documents,
            @Value("${policylens.demo.daily-visitors:50}") int visitors,
            @Value("${policylens.demo.daily-ai-requests:100}") int aiLimit) {
        this.db = db;
        this.claims = claims;
        this.documents = documents;
        this.visitorLimit = visitors;
        this.aiLimit = aiLimit;
    }

    @Transactional(rollbackFor = Exception.class)
    public ClaimResponse open(String sessionId) throws IOException {
        db.query("SELECT pg_advisory_xact_lock(hashtext(?))", rs -> {}, sessionId);
        var existing = db.queryForList("SELECT claim_reference FROM demo_visitors WHERE session_id=?", String.class, sessionId);
        if (!existing.isEmpty()) return claims.findByReference(existing.getFirst()).orElseThrow();
        take("visitors", visitorLimit);
        var policy = db.queryForList("SELECT id FROM policy_versions WHERE insurer_name=? AND product_name=? AND version_reference=?",
                Long.class,"HDFC ERGO General Insurance Company Limited","my:Optima Secure","HDFHLIP26058V082526");
        if (policy.isEmpty()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Demo policy has not been seeded");
        var claim = claims.createClaim(new CreateClaimRequest(policy.getFirst()));
        for (String name : new String[]{"hospital-bill","claim-form"}) {
            try (var input = new ClassPathResource("demo/" + name + ".pdf").getInputStream()) {
                documents.upload(claim.claimReference(), name + ".pdf", "application/pdf", input).orElseThrow();
            }
        }
        db.update("INSERT INTO demo_visitors VALUES (?,?)",sessionId,claim.claimReference());
        return claim;
    }

    public void reserveAiRequest() { take("AI requests", aiLimit); }

    private void take(String category, int limit) {
        if (limit <= 0 || db.update("""
                INSERT INTO demo_usage VALUES (CURRENT_DATE,?,1)
                ON CONFLICT (usage_day,category) DO UPDATE SET used=demo_usage.used+1
                WHERE demo_usage.used < ?
                """, category, limit) == 0) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Daily demo limit reached");
        }
    }
}
