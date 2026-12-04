package io.github.nimscreation.policylens.claim.dto;

import io.github.nimscreation.policylens.claim.enums.ReviewStatus;

import java.time.Instant;

public record ClaimResponse(
        String claimReference,
        Long policyVersionId,
        ReviewStatus reviewStatus,
        Instant createdAt
) {
}
