package io.github.nimscreation.policylens.claim.dto;

import java.math.BigDecimal;

public record AmountComparisonResponse(
        String claimReference,
        Status status,
        AmountEvidence billTotal,
        AmountEvidence claimedAmount,
        BigDecimal difference
) {
    public enum Status {
        MATCH,
        MISMATCH,
        NEEDS_REVIEW
    }

    public record AmountEvidence(
            long documentId,
            Integer pageNumber,
            BigDecimal value,
            String source
    ) {
        public AmountEvidence(long documentId, Integer pageNumber, BigDecimal value) {
            this(documentId, pageNumber, value, value == null ? "UNREADABLE" : "PDF_TEXT");
        }
    }
}