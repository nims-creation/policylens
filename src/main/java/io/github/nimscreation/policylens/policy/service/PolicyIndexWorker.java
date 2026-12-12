package io.github.nimscreation.policylens.policy.service;

import io.github.nimscreation.policylens.policy.repository.PolicyJobRepository;
import io.github.nimscreation.policylens.policy.repository.PolicyJobRepository.Work;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;

@Component
@Profile("!public-demo & !prepare-demo")
@ConditionalOnProperty(name = "policylens.ingestion.enabled", havingValue = "true", matchIfMissing = true)
public class PolicyIndexWorker {
    private final PolicyJobRepository jobs;
    private final PolicyPageChunker chunker;
    private final PolicyPageIndexService index;
    private final PolicyCollection collection;
    private final long delay;

    public PolicyIndexWorker(PolicyJobRepository jobs, PolicyPageChunker chunker,
            PolicyPageIndexService index, PolicyCollection collection,
            @Value("${policylens.ingestion.delay-seconds:10}") long delay) {
        this.jobs = jobs;
        this.chunker = chunker;
        this.index = index;
        this.collection = collection;
        this.delay = Math.max(1, delay);
    }

    @Scheduled(fixedDelay = 1000)
    public void poll() {
        jobs.take().ifPresent(this::process);
    }

    private void process(Work job) {
        int size;
        boolean last;
        try {
            var chunks = chunker.split(job.page());
            int end = Math.min(job.offset() + 8, chunks.size());
            size = end - job.offset();
            last = end == chunks.size();
            if (size > 0) {
                if (job.offset() == 0) collection.ensure();
                index.indexBatch(chunks.subList(job.offset(), end)).block(Duration.ofSeconds(80));
            }
        } catch (WebClientResponseException ex) {
            int code = ex.getStatusCode().value();
            boolean temporary = code == 429 || code == 408 || code >= 500;
            long seconds = Math.max(backoff(job), retryAfter(ex));
            jobs.fail(job, "HTTP " + code, temporary && job.failures() < 3, seconds,
                    code == 429 ? Math.max(60, seconds) : delay);
            return;
        } catch (RuntimeException ex) {
            // Provider bodies, keys and policy text do not belong in a public status response.
            jobs.fail(job, "INDEX_ERROR", job.failures() < 3, backoff(job), delay);
            return;
        }
        jobs.advance(job, size, last, size == 0 ? 0 : delay);
    }

    private static long backoff(Work job) {
        return 60L << Math.min(job.failures(), 3);
    }

    private static long retryAfter(WebClientResponseException ex) {
        String value = ex.getHeaders().getFirst("Retry-After");
        try {
            return Math.min(86400, Long.parseLong(value));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }
}
