package io.github.nimscreation.policylens.policy.service;

import com.google.genai.errors.ApiException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PolicyFailureTest {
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
