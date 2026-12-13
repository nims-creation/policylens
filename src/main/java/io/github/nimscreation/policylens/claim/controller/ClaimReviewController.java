package io.github.nimscreation.policylens.claim.controller;

import io.github.nimscreation.policylens.claim.dto.FinalizeClaimReviewRequest;
import io.github.nimscreation.policylens.claim.dto.RequestDocumentsRequest;
import io.github.nimscreation.policylens.claim.service.ClaimReviewService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
@RequestMapping("/api/claims/{claimReference}/review")
public class ClaimReviewController {

    private final ClaimReviewService reviewService;

    public ClaimReviewController(ClaimReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @PostMapping("/request-documents")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> requestDocuments(
            @PathVariable("claimReference") String claimReference,
            @RequestBody RequestDocumentsRequest request, java.security.Principal principal) {
        String actor = principal == null ? request.reviewerId() : principal.getName();

        return Mono.<Void>fromRunnable(() ->
                        reviewService.requestDocuments(claimReference, new RequestDocumentsRequest(actor, request.reason())))
                .subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/final-decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> finalizeReview(
            @PathVariable("claimReference") String claimReference,
            @RequestBody FinalizeClaimReviewRequest request, java.security.Principal principal) {
        String actor = principal == null ? request.reviewerId() : principal.getName();

        return Mono.<Void>fromRunnable(() ->
                        reviewService.finalizeReview(claimReference, new FinalizeClaimReviewRequest(request.decision(), actor, request.reason())))
                .subscribeOn(Schedulers.boundedElastic());
    }
}