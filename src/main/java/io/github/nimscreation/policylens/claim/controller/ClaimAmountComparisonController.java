package io.github.nimscreation.policylens.claim.controller;

import io.github.nimscreation.policylens.claim.dto.AmountComparisonResponse;
import io.github.nimscreation.policylens.claim.service.ClaimAmountComparisonService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
@RequestMapping("/api/claims/{claimReference}/review")
@RequiredArgsConstructor
public class ClaimAmountComparisonController {

    private final ClaimAmountComparisonService comparisonService;

    @GetMapping("/amount-comparison")
    public Mono<AmountComparisonResponse> compareAmounts(
            @PathVariable("claimReference") String claimReference,
            @RequestParam("billDocumentId") long billDocumentId,
            @RequestParam("formDocumentId") long formDocumentId) {

        return Mono.fromCallable(() -> comparisonService
                        .compare(claimReference, billDocumentId, formDocumentId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Document not found for this claim")))
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorMap(IllegalArgumentException.class, error ->
                        new ResponseStatusException(
                                HttpStatus.BAD_REQUEST, error.getMessage(), error));
    }
}