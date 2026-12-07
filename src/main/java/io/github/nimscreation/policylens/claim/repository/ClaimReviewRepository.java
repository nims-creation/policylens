package io.github.nimscreation.policylens.claim.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class ClaimReviewRepository {

    private final JdbcTemplate jdbc;

    public ClaimReviewRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<LockedClaim> lockClaim(String claimReference) {
        String sql = """
                SELECT id, review_status
                FROM claims
                WHERE claim_reference = ?
                FOR UPDATE
                """;

        return jdbc.query(sql, (rs, row) ->
                        new LockedClaim(rs.getLong("id"), rs.getString("review_status")),
                claimReference).stream().findFirst();
    }

    public boolean latestIsSameDocumentRequest(long claimId, String reviewerId, String reason) {
        String sql = """
                SELECT decision, reviewer_id, reason
                FROM claim_review_decisions
                WHERE claim_id = ?
                ORDER BY id DESC
                LIMIT 1
                """;

        return jdbc.query(sql, (rs, row) ->
                        "REQUEST_DOCUMENTS".equals(rs.getString("decision"))
                                && reviewerId.equals(rs.getString("reviewer_id"))
                                && reason.equals(rs.getString("reason")),
                claimId).stream().findFirst().orElse(false);
    }

    public void markInReview(long claimId) {
        jdbc.update("UPDATE claims SET review_status = 'IN_REVIEW' WHERE id = ?", claimId);
    }

    public void recordDocumentRequest(long claimId, String reviewerId, String reason) {
        String sql = """
                INSERT INTO claim_review_decisions (claim_id, decision, reviewer_id, reason)
                VALUES (?, 'REQUEST_DOCUMENTS', ?, ?)
                """;

        jdbc.update(sql, claimId, reviewerId, reason);
    }

    public record LockedClaim(long id, String status) {}
}