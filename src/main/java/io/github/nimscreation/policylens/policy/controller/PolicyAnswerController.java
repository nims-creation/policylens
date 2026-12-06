package io.github.nimscreation.policylens.policy.controller;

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

import java.util.concurrent.TimeoutException;

@RestController
@RequestMapping("/api/policy-versions")
public class PolicyAnswerController {

    private final PolicyAnswerService answerService;

    public PolicyAnswerController(PolicyAnswerService answerService) {
        this.answerService = answerService;
    }

    @PostMapping("/{policyVersionId}/answer")
    public Mono<PolicyAnswerResponse> answer(
            @PathVariable("policyVersionId") long policyVersionId,
            @RequestBody PolicySearchRequest request) {

        if (policyVersionId < 1 || request.question() == null || request.question().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "A positive policy version ID and a question are required");
        }

        return answerService.answer(policyVersionId, request.question().strip())
                .onErrorMap(TimeoutException.class, error ->
                        new ResponseStatusException(
                                HttpStatus.GATEWAY_TIMEOUT, "Policy answer timed out", error))
                .onErrorMap(error -> !(error instanceof ResponseStatusException), error ->
                        new ResponseStatusException(
                                HttpStatus.BAD_GATEWAY, "Could not generate a grounded policy answer", error));
    }
}