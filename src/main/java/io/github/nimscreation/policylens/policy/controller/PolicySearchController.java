package io.github.nimscreation.policylens.policy.controller;

import io.github.nimscreation.policylens.ai.ProviderFailure;
import io.github.nimscreation.policylens.policy.dto.PolicySearchHit;
import io.github.nimscreation.policylens.policy.dto.PolicySearchRequest;
import io.github.nimscreation.policylens.policy.service.PolicySearchService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.util.List;

@RestController
@RequestMapping("/api/policy-versions")
public class PolicySearchController {

    private final PolicySearchService searchService;

    public PolicySearchController(PolicySearchService searchService) {
        this.searchService = searchService;
    }

    @PostMapping("/{policyVersionId}/search")
    public Mono<List<PolicySearchHit>> search(
            @PathVariable("policyVersionId") long policyVersionId,
            @RequestBody PolicySearchRequest request) {

        if (policyVersionId < 1 || request.question() == null || request.question().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "A positive policy version ID and a question are required");
        }

        return searchService.search(policyVersionId, request.question())
                .onErrorMap(ProviderFailure::forPolicy);
    }
}