package io.github.nimscreation.policylens.document.controller;

import io.github.nimscreation.policylens.document.dto.ClaimDocumentResponse;
import io.github.nimscreation.policylens.document.service.ClaimDocumentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;

@RestController
@RequestMapping("/api/claims/{claimReference}/documents")
@RequiredArgsConstructor
public class ClaimDocumentController {

    private final ClaimDocumentService documentService;

    @GetMapping
    public Mono<List<ClaimDocumentResponse>> listDocuments(
            @PathVariable("claimReference") String claimReference) {

        return Mono.fromCallable(() -> documentService.listByClaimReference(claimReference)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Claim not found")))
                .subscribeOn(Schedulers.boundedElastic());
    }
}