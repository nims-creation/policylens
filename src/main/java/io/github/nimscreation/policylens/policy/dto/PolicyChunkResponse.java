package io.github.nimscreation.policylens.policy.dto;

public record PolicyChunkResponse(
        long policyVersionId,
        String versionReference,
        int pageNumber,
        int chunkNumber,
        String heading,
        String text
) {
}