package io.github.nimscreation.policylens.claim.service;

import io.github.nimscreation.policylens.claim.controller.ClaimAmountExplanationController;
import io.github.nimscreation.policylens.claim.dto.AmountComparisonResponse;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Flux;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class ComparisonStreamTest {
    @Test
    void streamsOrderedTokensAndAnExplicitTerminalEvent() throws Exception {
        var comparisons = mock(ClaimAmountComparisonService.class);
        var summaries = mock(ClaimAmountExplanationService.class);
        var result = new AmountComparisonResponse("demo", AmountComparisonResponse.Status.MATCH, null, null, null);
        when(comparisons.compare("demo",1,2)).thenReturn(Optional.of(result));
        when(summaries.stream(result)).thenReturn(Flux.fromIterable(List.of("First","Second")));
        var response = WebTestClient.bindToController(new ClaimAmountExplanationController(comparisons,summaries)).build()
                .get().uri("/api/claims/demo/review/amount-explanation/stream?billDocumentId=1&formDocumentId=2")
                .exchange().expectStatus().isOk().expectBody(String.class).returnResult().getResponseBody();
        assertTrue(response.contains("event:token") && response.contains("event:done"));
        assertTrue(response.indexOf("First") < response.indexOf("Second") && response.indexOf("Second") < response.indexOf("event:done"));
    }
}
