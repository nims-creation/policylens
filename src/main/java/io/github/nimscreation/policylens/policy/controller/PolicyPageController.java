package io.github.nimscreation.policylens.policy.controller;

import io.github.nimscreation.policylens.policy.dto.PolicyPageResponse;
import io.github.nimscreation.policylens.policy.service.PolicyPageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.IOException;

@RestController
@RequestMapping("/api/policy-versions")
@RequiredArgsConstructor
public class PolicyPageController {

    private final PolicyPageService policyPageService;

    @GetMapping("/{policyVersionId}/pages/{pageNumber}")
    public Mono<PolicyPageResponse> getPage(
            @PathVariable("policyVersionId") long policyVersionId,
            @PathVariable("pageNumber") int pageNumber) {

        return Mono.fromCallable(() -> policyPageService.findPage(policyVersionId, pageNumber)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Policy version or page not found")))
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorMap(IllegalArgumentException.class, error ->
                        new ResponseStatusException(HttpStatus.BAD_REQUEST, error.getMessage(), error))
                .onErrorMap(IOException.class, error ->
                        new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                                "Could not read the registered policy PDF", error));
    }
}