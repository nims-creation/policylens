package io.github.nimscreation.policylens.document.controller;

import io.github.nimscreation.policylens.document.service.DocumentScanService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
@RequiredArgsConstructor
public class DocumentScanController {
    private final DocumentScanService scanner;

    @PostMapping("/api/claims/{reference}/documents/{id}/scan")
    public Mono<DocumentScanService.PageResult> scan(@PathVariable String reference,
            @PathVariable long id, @RequestParam(defaultValue = "1") int page) {
        return Mono.fromCallable(() -> scanner.scan(reference, id, page))
                .subscribeOn(Schedulers.boundedElastic());
    }
}
