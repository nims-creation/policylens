package io.github.nimscreation.policylens.claim.controller;

import io.github.nimscreation.policylens.claim.service.ClaimAmountComparisonService;
import io.github.nimscreation.policylens.claim.service.ClaimAmountExplanationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
@RequestMapping("/api/claims/{claimReference}/review")
@RequiredArgsConstructor
public class ClaimAmountExplanationController {

    private final ClaimAmountComparisonService comparisonService;
    private final ClaimAmountExplanationService explanationService;

    @PostMapping(value = "/amount-explanation", produces = MediaType.TEXT_PLAIN_VALUE)
    public Mono<String> explainAmounts(
            @PathVariable("claimReference") String claimReference,
            @RequestParam("billDocumentId") long billDocumentId,
            @RequestParam("formDocumentId") long formDocumentId) {

        return Mono.fromCallable(() -> comparisonService
                        .compare(claimReference, billDocumentId, formDocumentId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Document not found for this claim")))
                .onErrorMap(IllegalArgumentException.class, error ->
                        new ResponseStatusException(HttpStatus.BAD_REQUEST, error.getMessage(), error))
                .map(comparison -> {
                    try {
                        return explanationService.explain(comparison);
                    } catch (RuntimeException error) {
                        throw new ResponseStatusException(
                                HttpStatus.BAD_GATEWAY, "Could not generate claim explanation", error);
                    }
                })
                .subscribeOn(Schedulers.boundedElastic());
    }
}