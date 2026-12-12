package io.github.nimscreation.policylens.policy.service;

import io.github.nimscreation.policylens.policy.dto.PolicyPageResponse;
import io.github.nimscreation.policylens.policy.repository.PolicyJobRepository;
import io.github.nimscreation.policylens.policy.repository.PolicyJobRepository.Work;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import static org.mockito.Mockito.*;

class PolicyIndexWorkerTest {
    private final PolicyJobRepository jobs = mock(PolicyJobRepository.class);
    private final PolicyPageChunker chunker = new PolicyPageChunker();
    private final PolicyPageIndexService index = mock(PolicyPageIndexService.class);
    private final PolicyCollection collection = mock(PolicyCollection.class);
    private final PolicyIndexWorker worker = new PolicyIndexWorker(jobs, chunker, index, collection, 10);

    private Work next(String text, int offset, int failures) {
        var job = new Work(UUID.randomUUID(), new PolicyPageResponse(4, "test", 1, text), offset, 1, failures);
        when(jobs.take()).thenReturn(Optional.of(job));
        return job;
    }

    @Test
    void resumesAtFirstUnconfirmedChunk() {
        var text = IntStream.rangeClosed(1, 10).mapToObj(i -> "1." + i + ". Clause")
                .collect(Collectors.joining("\n"));
        var job = next(text, 8, 0);
        var tail = chunker.split(job.page()).subList(8, 10);
        when(index.indexBatch(tail)).thenReturn(Mono.empty());
        worker.poll();
        verify(index).indexBatch(tail);
        verify(jobs).advance(job, 2, true, 10);
    }

    @Test
    void blankPagesSkipProviderCalls() {
        var job = next("", 0, 0);
        worker.poll();
        verify(jobs).advance(job, 0, true, 0);
        verifyNoInteractions(collection, index);
    }

    @Test
    void rateLimitPausesQueueAndEventuallyRequiresManualRetry() {
        var headers = new HttpHeaders();
        headers.set("Retry-After", "120");
        var error = WebClientResponseException.create(429, "Too Many Requests", headers, null, null);
        when(index.indexBatch(anyList())).thenReturn(Mono.error(error));
        var first = next("Policy clause", 0, 0);
        worker.poll();
        verify(jobs).fail(first, "HTTP 429", true, 120, 120);
        var last = next("Policy clause", 0, 3);
        worker.poll();
        verify(jobs).fail(last, "HTTP 429", false, 480, 480);
        verify(jobs, never()).advance(any(), anyInt(), anyBoolean(), anyLong());
    }
}
