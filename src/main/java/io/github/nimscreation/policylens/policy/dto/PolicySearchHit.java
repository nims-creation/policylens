package io.github.nimscreation.policylens.policy.dto;

public record PolicySearchHit(
        double score,
        long policyVersionId,
        String versionReference,
        int pageNumber,
        int chunkNumber,
        String heading,
        String text
) {
}