package io.github.nimscreation.policylens.claim.service;

import io.github.nimscreation.policylens.claim.dto.FinalizeClaimReviewRequest;
import io.github.nimscreation.policylens.claim.dto.RequestDocumentsRequest;
import io.github.nimscreation.policylens.claim.enums.ReviewStatus;
import io.github.nimscreation.policylens.claim.repository.ClaimReviewRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ClaimReviewService {

    private final ClaimReviewRepository repository;

    public ClaimReviewService(ClaimReviewRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void requestDocuments(String claimReference, RequestDocumentsRequest request) {
        applyDecision(claimReference, "REQUEST_DOCUMENTS", ReviewStatus.IN_REVIEW,
                request.reviewerId(), request.reason());
    }

    @Transactional
    public void finalizeReview(String claimReference, FinalizeClaimReviewRequest request) {
        if (request.decision() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Final decision is required");
        }

        applyDecision(claimReference, request.decision().name(), ReviewStatus.REVIEWED,
                request.reviewerId(), request.reason());
    }

    private void applyDecision(String claimReference, String decision, ReviewStatus targetStatus,
                               String rawReviewerId, String rawReason) {
        String reviewerId = requiredText(rawReviewerId, "Reviewer ID");
        String reason = requiredText(rawReason, "Reason");

        if (reviewerId.codePointCount(0, reviewerId.length()) > 128) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Reviewer ID must be at most 128 characters");
        }

        var claim = repository.lockClaim(claimReference)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Claim not found"));

        if (claim.status() == targetStatus
                && repository.latestMatches(claim.id(), decision, reviewerId, reason)) {
            return;
        }

        if (claim.status() == ReviewStatus.REVIEWED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "This claim already has a final review decision");
        }

        if (claim.status() != targetStatus) {
            repository.updateStatus(claim.id(), targetStatus);
        }

        repository.recordDecision(claim.id(), decision, reviewerId, reason);
    }

    private String requiredText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " is required");
        }
        return value.strip();
    }
}