package io.github.nimscreation.policylens.demo;

import io.github.nimscreation.policylens.claim.dto.ClaimResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.WebSession;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
@Profile("public-demo")
@RequiredArgsConstructor
public class PublicDemoController {
    private final PublicDemoService demo;

    @PostMapping("/api/demo/claim")
    public Mono<ClaimResponse> open(WebSession session) {
        return Mono.fromCallable(() -> demo.open(session.getId())).subscribeOn(Schedulers.boundedElastic())
                .doOnNext(claim -> {
                    session.getAttributes().put("claim", claim.claimReference());
                    session.getAttributes().put("policy", claim.policyVersionId());
                });
    }
}
