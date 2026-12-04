package io.github.nimscreation.policylens.claim.controller;

import io.github.nimscreation.policylens.claim.dto.ClaimResponse;
import io.github.nimscreation.policylens.claim.dto.CreateClaimRequest;
import io.github.nimscreation.policylens.claim.service.ClaimService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
@RequestMapping("/api/claims")
@RequiredArgsConstructor
public class ClaimController {

    private final ClaimService claimService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<ClaimResponse> createClaim(@RequestBody CreateClaimRequest request) {
        return Mono.fromCallable(() -> claimService.createClaim(request))
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorMap(IllegalArgumentException.class, error ->
                        new ResponseStatusException(
                                HttpStatus.BAD_REQUEST, error.getMessage(), error));
    }


    @GetMapping("/{claimReference}")
    public Mono<ClaimResponse> getClaim(
            @PathVariable("claimReference") String claimReference) {
        return Mono.fromCallable(() -> claimService.findByReference(claimReference)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Claim not found")))
                .subscribeOn(Schedulers.boundedElastic());
    }
}