package io.github.nimscreation.policylens.policy.dto;

public record PolicyPageResponse(
        long policyVersionId,
        String versionReference,
        int pageNumber,
        String text
) {
}