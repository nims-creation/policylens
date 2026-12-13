package io.github.nimscreation.policylens.ai;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.*;

class GeminiConfigurationTest {
    private final GeminiConfiguration config = new GeminiConfiguration();

    @Test
    void passesResolvedKeyToSdk() {
        var env = new MockEnvironment().withProperty("spring.ai.google.genai.api-key", " offline-test ");
        try (var client = config.googleGenAiClient(env)) {
            assertEquals("offline-test", client.apiKey());
        }
    }

    @Test
    void rejectsMissingOrUnresolvedCredentialsBeforeCallingGemini() {
        assertThrows(IllegalStateException.class, () -> config.googleGenAiClient(new MockEnvironment()));
        for (String value : new String[]{"  ", "${UNRESOLVED_TEST_CREDENTIAL}"}) {
            var env = new MockEnvironment().withProperty("spring.ai.google.genai.api-key", value);
            env.setIgnoreUnresolvableNestedPlaceholders(true);
            assertThrows(IllegalStateException.class, () -> config.googleGenAiClient(env));
        }
    }
}
