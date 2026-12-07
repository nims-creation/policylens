package io.github.nimscreation.policylens.claim.service;

import io.github.nimscreation.policylens.claim.dto.RequestDocumentsRequest;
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
        String reviewerId = requiredText(request.reviewerId(), "Reviewer ID");
        String reason = requiredText(request.reason(), "Reason");

        if (reviewerId.codePointCount(0, reviewerId.length()) > 128) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Reviewer ID must be at most 128 characters");
        }

        var claim = repository.lockClaim(claimReference)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Claim not found"));

        if (!"NEW".equals(claim.status()) && !"IN_REVIEW".equals(claim.status())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "This claim is closed for document requests");
        }

        if ("IN_REVIEW".equals(claim.status())
                && repository.latestIsSameDocumentRequest(claim.id(), reviewerId, reason)) {
            return;
        }

        if ("NEW".equals(claim.status())) {
            repository.markInReview(claim.id());
        }

        repository.recordDocumentRequest(claim.id(), reviewerId, reason);
    }

    private String requiredText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " is required");
        }
        return value.strip();
    }
}