package io.github.nimscreation.policylens.claim.dto;

import io.github.nimscreation.policylens.claim.enums.FinalReviewDecision;

public record FinalizeClaimReviewRequest(
        FinalReviewDecision decision,
        String reviewerId,
        String reason
) {
}