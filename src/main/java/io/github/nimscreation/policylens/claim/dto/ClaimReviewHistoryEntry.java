package io.github.nimscreation.policylens.claim.dto;

import java.time.Instant;

public record ClaimReviewHistoryEntry(
        long id,
        String decision,
        String reviewerId,
        String reason,
        Instant decidedAt
) {
}