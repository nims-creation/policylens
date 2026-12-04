package io.github.nimscreation.policylens.document.dto;

import java.time.Instant;

public record ClaimDocumentResponse(
        Long documentId,
        String originalFilename,
        String contentType,
        long fileSizeBytes,
        Instant uploadedAt
) {
}