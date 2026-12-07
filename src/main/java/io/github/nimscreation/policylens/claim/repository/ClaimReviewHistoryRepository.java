package io.github.nimscreation.policylens.claim.repository;

import io.github.nimscreation.policylens.claim.dto.ClaimReviewHistoryEntry;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class ClaimReviewHistoryRepository {

    private final JdbcTemplate jdbc;

    public ClaimReviewHistoryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<List<ClaimReviewHistoryEntry>> findByClaimReference(String claimReference) {
        String sql = """
                SELECT d.id, d.decision, d.reviewer_id, d.reason, d.decided_at
                FROM claims c
                LEFT JOIN claim_review_decisions d ON d.claim_id = c.id
                WHERE c.claim_reference = ?
                ORDER BY d.decided_at DESC, d.id DESC
                """;

        return jdbc.query(sql, rs -> {
            if (!rs.next()) {
                return Optional.empty();
            }

            List<ClaimReviewHistoryEntry> entries = new ArrayList<>();
            do {
                Long decisionId = rs.getObject("id", Long.class);
                if (decisionId != null) {
                    entries.add(new ClaimReviewHistoryEntry(
                            decisionId,
                            rs.getString("decision"),
                            rs.getString("reviewer_id"),
                            rs.getString("reason"),
                            rs.getTimestamp("decided_at").toInstant()
                    ));
                }
            } while (rs.next());

            return Optional.of(List.copyOf(entries));
        }, claimReference);
    }
}