package io.github.nimscreation.policylens.document.controller;

import io.github.nimscreation.policylens.document.service.DocumentScanService;
import io.github.nimscreation.policylens.document.service.VerifiedAmounts;
import io.github.nimscreation.policylens.document.service.VerifiedAmounts.Role;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
public class DocumentScanController {
    private final DocumentScanService scanner;

    private final VerifiedAmounts amounts;

    public DocumentScanController(DocumentScanService scanner, VerifiedAmounts amounts) {
        this.scanner = scanner;
        this.amounts = amounts;
    }

    @PostMapping("/api/claims/{reference}/documents/{id}/verified-amount")
    @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public Mono<Void> verify(@PathVariable String reference, @PathVariable long id,
            @RequestBody VerifiedAmounts.Entry entry, java.security.Principal principal) {
        String actor = principal == null ? entry.reviewerId() : principal.getName();
        return Mono.fromCallable(() -> {
            amounts.save(reference, id, new VerifiedAmounts.Entry(entry.role(), entry.pageNumber(), entry.amountInr(), entry.billNumber(), actor));
            return true;
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    @PostMapping("/api/claims/{reference}/documents/{id}/scan")
    public Mono<DocumentScanService.PageResult> scan(@PathVariable String reference,
            @PathVariable long id, @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) Role role) {
        return Mono.fromCallable(() -> scanner.scan(reference, id, page, role))
                .subscribeOn(Schedulers.boundedElastic());
    }
}
