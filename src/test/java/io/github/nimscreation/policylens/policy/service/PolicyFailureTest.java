package io.github.nimscreation.policylens.policy.service;

import com.google.genai.errors.ApiException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PolicyFailureTest {
    @Test
    void distinguishesNetworkFailuresWithoutPrintingMessages() {
        assertEquals("dns", PolicySearchService.failureCategory(
                new RuntimeException(new java.net.UnknownHostException("sensitive host"))));
        assertEquals("tls", PolicySearchService.failureCategory(
                new RuntimeException(new javax.net.ssl.SSLHandshakeException("private details"))));
        assertEquals("timeout", PolicySearchService.failureCategory(new java.net.SocketTimeoutException()));
        assertEquals("ConnectException", PolicySearchService.failureCategory(
                new RuntimeException(new java.net.ConnectException("sensitive host"))));
    }

    @Test
    void badRequestLogsOnlyFixedReasonsEvenForUntrustedProviderFields() {
        var badKey = new ApiException(400, "INVALID_ARGUMENT", "API key not valid. private-marker");
        assertEquals("genai-http-400 reason=api-key",
                PolicyAnswerService.failureCategory(new RuntimeException(badKey)));
        assertEquals("genai-http-400 reason=unknown", PolicyAnswerService.failureCategory(
                new ApiException(400, "secret-status", "private input\nforged log")));
        assertEquals("genai-http-400 reason=failed-precondition", PolicyAnswerService.failureCategory(
                new ApiException(400, "FAILED_PRECONDITION", null)));
        assertEquals("genai-http-400 reason=input-size", PolicyAnswerService.failureCategory(
                new ApiException(400, "INVALID_ARGUMENT", "Input token count exceeds the maximum")));
        assertEquals("genai-http-400 reason=generation-config", PolicyAnswerService.failureCategory(
                new ApiException(400, "INVALID_ARGUMENT", "Invalid generationConfig.temperature")));
    }

    @Test
    void classifiesWrappedProviderFailuresWithoutLoggingPayloads() {
        var limit = new ApiException(429, "RESOURCE_EXHAUSTED", "sensitive input");
        assertEquals("genai-http-429", PolicyAnswerService.failureCategory(new RuntimeException(limit)));
        assertEquals("IllegalStateException", PolicyAnswerService.failureCategory(
                new IllegalStateException("sensitive input")));
        assertEquals("invalid-citation", PolicyAnswerService.failureCategory(
                new IllegalStateException("Policy answer cited an unknown passage")));
    }
}
