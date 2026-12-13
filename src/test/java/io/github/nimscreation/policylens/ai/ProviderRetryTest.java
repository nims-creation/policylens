package io.github.nimscreation.policylens.ai;

import com.google.genai.Client;
import com.google.genai.errors.ApiException;
import com.sun.net.httpserver.HttpServer;
import io.github.nimscreation.policylens.policy.service.PolicyQuestionEmbeddingService;
import io.github.nimscreation.policylens.policy.service.PolicySearchService;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.Exceptions;
import reactor.core.publisher.Mono;
import static org.junit.jupiter.api.Assertions.*;

class ProviderRetryTest {
    private static WebClientResponseException status(int code, String delay) {
        var headers = new HttpHeaders();
        if (delay != null) headers.set(HttpHeaders.RETRY_AFTER, delay);
        return WebClientResponseException.create(code, "test", headers, null, null);
    }

    @Test
    void respectsCooldownsOrFailsWithoutShorteningThem() {
        assertEquals(Duration.ofSeconds(4), ProviderRetry.delay(status(429, "4"), 0, Instant.EPOCH));
        assertEquals(Duration.ofSeconds(3), ProviderRetry.delay(
                status(503, "Thu, 1 Jan 1970 00:00:03 GMT"), 0, Instant.EPOCH));
        for (String value : new String[]{"60", "invalid", "999999999999999999999"}) {
            var calls = new AtomicInteger();
            var error = status(429, value);
            assertSame(error, assertThrows(WebClientResponseException.class, () ->
                    ProviderRetry.read(Mono.defer(() -> {
                        calls.incrementAndGet();
                        return Mono.error(error);
                    }), Duration.ofSeconds(1), Duration.ofSeconds(2)).block()));
            assertEquals(1, calls.get());
        }
    }

    @Test
    void filtersPermanentAndMalformedFailures() {
        for (int code : new int[]{400, 401, 403, 404, 422, 501})
            assertFalse(ProviderRetry.transientFailure(status(code, null)));
        assertFalse(ProviderRetry.transientFailure(new IllegalStateException("invalid-citation")));
        assertFalse(ProviderRetry.transientFailure(new javax.net.ssl.SSLHandshakeException("TLS")));
        assertTrue(ProviderRetry.transientFailure(new RuntimeException(new ApiException(429, "rate", "test"))));
    }

    @Test
    void timeoutCanRecoverButTotalDeadlineCancelsBackoff() {
        var calls = new AtomicInteger();
        Mono<String> call = Mono.defer(() -> calls.incrementAndGet() == 1 ? Mono.never() : Mono.just("ok"));
        assertEquals("ok", ProviderRetry.read(call, Duration.ofMillis(100), Duration.ofSeconds(4)).block());
        assertEquals(2, calls.get());
        calls.set(0);
        var ex = assertThrows(RuntimeException.class, () -> ProviderRetry.read(call,
                Duration.ofMillis(20), Duration.ofMillis(200)).block());
        assertInstanceOf(TimeoutException.class, Exceptions.unwrap(ex));
        assertEquals(1, calls.get());
    }

    @Test
    void retryingVectorSearchDoesNotReembedQuestion() {
        var embeds = new AtomicInteger();
        var searches = new AtomicInteger();
        var embedding = new PolicyQuestionEmbeddingService(WebClient.builder().exchangeFunction(request -> {
            embeds.incrementAndGet();
            return Mono.just(ClientResponse.create(HttpStatus.OK).headers(h -> h.setContentType(MediaType.APPLICATION_JSON))
                    .body("{\"embedding\":{\"values\":[" + "0,".repeat(3071) + "1]}}").build());
        }), "test");
        var service = new PolicySearchService(embedding, WebClient.builder().exchangeFunction(request ->
                Mono.just(searches.incrementAndGet() == 1 ? ClientResponse.create(HttpStatus.BAD_GATEWAY).build()
                        : ClientResponse.create(HttpStatus.OK).headers(h -> h.setContentType(MediaType.APPLICATION_JSON))
                        .body("{\"result\":{\"points\":[]}}").build())), "http://localhost");
        assertTrue(service.search(1, "test").block().isEmpty());
        assertEquals(1, embeds.get());
        assertEquals(2, searches.get());
    }

    @Test
    void chatRetriesAtOneLayerOnlyAndStopsOnAuthFailure() throws Exception {
        var calls = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                exchange.getRequestBody().readAllBytes();
                int code = calls.incrementAndGet() <= 3 ? 502 : 403;
                byte[] body = ("{\"error\":{\"code\":" + code + ",\"message\":\"test\"}}").getBytes();
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(code, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        try (var client = Client.builder().apiKey("test").httpOptions(GeminiConfiguration.httpOptions()
                .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).build()).build()) {
            var model = GoogleGenAiChatModel.builder().genAiClient(client)
                    .retryTemplate(new GeminiConfiguration().geminiRetryTemplate()).build();
            assertThrows(RuntimeException.class, () -> model.call("test"));
            assertEquals(3, calls.get());
            assertThrows(RuntimeException.class, () -> model.call("test"));
            assertEquals(4, calls.get());
        } finally {
            server.stop(0);
        }
    }
}
