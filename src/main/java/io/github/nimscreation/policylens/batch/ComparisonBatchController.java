package io.github.nimscreation.policylens.batch;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
@RequestMapping("/api/review-batches/{id}")
@RequiredArgsConstructor
public class ComparisonBatchController {
    private final ComparisonBatchService batches;

    @PutMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Mono<Void> submit(@PathVariable UUID id, @RequestBody List<ComparisonBatchService.Item> items) {
        return Mono.fromCallable(() -> { batches.submit(id, items); return true; })
                .subscribeOn(Schedulers.boundedElastic()).then();
    }

    @GetMapping
    public Mono<List<Map<String,Object>>> results(@PathVariable UUID id) {
        return Mono.fromCallable(() -> batches.results(id)).subscribeOn(Schedulers.boundedElastic());
    }
}
