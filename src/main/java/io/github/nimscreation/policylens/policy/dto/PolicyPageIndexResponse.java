package io.github.nimscreation.policylens.policy.dto;

public record PolicyPageIndexResponse(
        long policyVersionId,
        String versionReference,
        int pageNumber,
        int indexedChunks
) {
}