package io.github.nimscreation.policylens.policy.controller;

import io.github.nimscreation.policylens.policy.dto.PolicySummary;
import io.github.nimscreation.policylens.policy.service.PolicyCatalog;
import java.util.List;
import java.util.concurrent.Callable;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
@Profile("!public-demo & !prepare-demo")
@RequestMapping("/api/policy-versions")
public class PolicyCatalogController {
    private final PolicyCatalog catalog;

    public PolicyCatalogController(PolicyCatalog catalog) {
        this.catalog = catalog;
    }

    private static <T> Mono<T> blocking(Callable<T> action) {
        return Mono.fromCallable(action).subscribeOn(Schedulers.boundedElastic());
    }

    @GetMapping
    public Mono<List<PolicySummary>> list() {
        return blocking(catalog::list);
    }

    @GetMapping("/{id}")
    public Mono<PolicySummary> get(@PathVariable long id) {
        return blocking(() -> catalog.get(id));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Mono<PolicySummary> upload(@RequestParam String insurerName, @RequestParam String productName,
            @RequestParam String versionReference, @RequestPart("file") FilePart file) {
        return blocking(() -> {
            try (var stream = DataBufferUtils.subscriberInputStream(file.content(), 1)) {
                return catalog.upload(insurerName, productName, versionReference, stream.readNBytes(10485761));
            }
        });
    }

    @PostMapping("/{id}/index")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Mono<PolicySummary> indexExisting(@PathVariable long id) {
        return blocking(() -> catalog.indexExisting(id));
    }

    @PutMapping("/{id}/active")
    public Mono<PolicySummary> activate(@PathVariable long id, @RequestParam boolean active) {
        return blocking(() -> catalog.activate(id, active));
    }

    @PostMapping("/{id}/retry")
    public Mono<PolicySummary> retry(@PathVariable long id) {
        return blocking(() -> catalog.retry(id));
    }
}
