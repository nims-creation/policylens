package io.github.nimscreation.policylens.batch;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@RequiredArgsConstructor
public class ComparisonBatchWorker {
    private final ComparisonBatchService batches;

    @Scheduled(fixedDelayString = "${policylens.batch.poll-ms:2000}")
    public void drain() {
        for (int i = 0; i < 32 && batches.processOne(); i++) {
            // Each call commits one job and releases its row lock.
        }
    }
}
