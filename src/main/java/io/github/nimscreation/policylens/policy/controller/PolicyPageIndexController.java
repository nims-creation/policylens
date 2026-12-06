package io.github.nimscreation.policylens.policy.controller;

import io.github.nimscreation.policylens.policy.dto.PolicyPageIndexResponse;
import io.github.nimscreation.policylens.policy.service.PolicyPageIndexService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.util.concurrent.TimeoutException;

@RestController
@RequestMapping("/api/policy-versions")
public class PolicyPageIndexController {

    private final PolicyPageIndexService indexService;

    public PolicyPageIndexController(PolicyPageIndexService indexService) {
        this.indexService = indexService;
    }

    @PostMapping("/{policyVersionId}/pages/{pageNumber}/index")
    public Mono<PolicyPageIndexResponse> indexPage(
            @PathVariable("policyVersionId") long policyVersionId,
            @PathVariable("pageNumber") int pageNumber) {

        if (policyVersionId < 1 || pageNumber < 1) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Policy version ID and page number must be positive");
        }

        return indexService.indexPage(policyVersionId, pageNumber)
                .onErrorMap(IOException.class, error -> new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR, "Could not read the policy PDF", error))
                .onErrorMap(TimeoutException.class, error -> new ResponseStatusException(
                        HttpStatus.GATEWAY_TIMEOUT, "Policy indexing timed out", error))
                .onErrorMap(error -> !(error instanceof ResponseStatusException),
                        error -> new ResponseStatusException(
                                HttpStatus.BAD_GATEWAY, "Could not index policy chunks", error));
    }
}