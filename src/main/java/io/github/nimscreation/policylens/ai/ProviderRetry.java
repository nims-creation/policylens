package io.github.nimscreation.policylens.ai;

import com.google.genai.errors.ApiException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeoutException;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

public final class ProviderRetry {
    private static final Set<Integer> TEMPORARY = Set.of(408, 429, 500, 502, 503, 504);
    static final int ATTEMPTS = 3;

    private ProviderRetry() {}

    static boolean transientFailure(Throwable error) {
        for (int i = 0; i < 12 && error != null; i++, error = error.getCause()) {
            if (error instanceof ApiException api) return TEMPORARY.contains(api.code());
            if (error instanceof WebClientResponseException http)
                return TEMPORARY.contains(http.getStatusCode().value());
            if (error instanceof SocketTimeoutException || error instanceof TimeoutException
                    || error instanceof ConnectException) return true;
        }
        return false;
    }

    static Duration delay(Throwable error, long retries, Instant now) {
        long base = 1000L << retries;
        Duration backoff = Duration.ofMillis(base + ThreadLocalRandom.current().nextLong(250));
        if (!(error instanceof WebClientResponseException http)) return backoff;
        String value = http.getHeaders().getFirst(HttpHeaders.RETRY_AFTER);
        if (value == null) return backoff;
        Duration requested;
        try {
            value = value.trim();
            requested = value.matches("[0-9]+") ? Duration.ofSeconds(Long.parseLong(value))
                    : Duration.between(now, ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant());
        } catch (NumberFormatException | DateTimeParseException invalid) {
            return null;
        }
        // Long cooldowns belong outside an interactive request. Never shorten a server delay.
        if (requested.compareTo(Duration.ofSeconds(5)) > 0) return null;
        return requested.compareTo(backoff) > 0 ? requested : backoff;
    }

    public static <T> Mono<T> read(Mono<T> request, Duration attempt, Duration total) {
        return request.timeout(attempt)
                .retryWhen(Retry.from(signals -> signals.concatMap(signal -> {
                    Throwable error = signal.failure();
                    if (signal.totalRetries() >= ATTEMPTS - 1 || !transientFailure(error)) return Mono.error(error);
                    Duration pause = delay(error, signal.totalRetries(), Instant.now());
                    return pause == null ? Mono.error(error) : Mono.delay(pause);
                })))
                .timeout(total);
    }
}
