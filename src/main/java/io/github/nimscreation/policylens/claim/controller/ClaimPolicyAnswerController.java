package io.github.nimscreation.policylens.claim.controller;

import io.github.nimscreation.policylens.claim.service.ClaimService;
import io.github.nimscreation.policylens.policy.dto.PolicyAnswerResponse;
import io.github.nimscreation.policylens.policy.dto.PolicySearchRequest;
import io.github.nimscreation.policylens.policy.service.PolicyAnswerService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.TimeoutException;

@RestController
@RequestMapping("/api/claims/{claimReference}/review")
public class ClaimPolicyAnswerController {

    private final ClaimService claimService;
    private final PolicyAnswerService policyAnswerService;

    public ClaimPolicyAnswerController(
            ClaimService claimService,
            PolicyAnswerService policyAnswerService) {
        this.claimService = claimService;
        this.policyAnswerService = policyAnswerService;
    }

    @PostMapping("/policy-answer")
    public Mono<PolicyAnswerResponse> answer(
            @PathVariable("claimReference") String claimReference,
            @RequestBody PolicySearchRequest request) {

        if (request.question() == null || request.question().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A question is required");
        }

        String question = request.question().strip();

        return Mono.fromCallable(() -> claimService.findByReference(claimReference)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Claim not found")))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(claim -> policyAnswerService.answer(claim.policyVersionId(), question)
                        .onErrorMap(TimeoutException.class, error ->
                                new ResponseStatusException(
                                        HttpStatus.GATEWAY_TIMEOUT, "Policy answer timed out", error))
                        .onErrorMap(error -> !(error instanceof ResponseStatusException), error ->
                                new ResponseStatusException(
                                        HttpStatus.BAD_GATEWAY, "Could not generate policy answer", error)));
    }
}