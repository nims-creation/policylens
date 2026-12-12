package io.github.nimscreation.policylens.policy.dto;

import java.time.Instant;

public record PolicySummary(long id, String insurerName, String productName, String versionReference,
        boolean active, String state, Integer totalPages, int completedPages, int skippedPages,
        int indexedChunks, int failures, Instant nextAttempt, String lastError) {}
