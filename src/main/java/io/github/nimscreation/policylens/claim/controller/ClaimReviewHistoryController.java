package io.github.nimscreation.policylens.claim.controller;

import io.github.nimscreation.policylens.claim.dto.ClaimReviewHistoryEntry;
import io.github.nimscreation.policylens.claim.repository.ClaimReviewHistoryRepository;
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
@RequestMapping("/api/claims/{claimReference}/review")
public class ClaimReviewHistoryController {

    private final ClaimReviewHistoryRepository historyRepository;

    public ClaimReviewHistoryController(ClaimReviewHistoryRepository historyRepository) {
        this.historyRepository = historyRepository;
    }

    @GetMapping("/history")
    public Mono<List<ClaimReviewHistoryEntry>> getHistory(
            @PathVariable("claimReference") String claimReference) {

        return Mono.fromCallable(() -> historyRepository.findByClaimReference(claimReference)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Claim not found")))
                .subscribeOn(Schedulers.boundedElastic());
    }
}