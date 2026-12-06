package io.github.nimscreation.policylens.policy.dto;

import java.util.List;

public record PolicyAnswerResponse(
        Status status,
        String answer,
        List<Citation> citations
) {
    public enum Status {
        ANSWERED,
        INSUFFICIENT_EVIDENCE
    }

    public record Citation(
            long policyVersionId,
            String versionReference,
            int pageNumber,
            int chunkNumber,
            String heading,
            String text
    ) {
    }
}