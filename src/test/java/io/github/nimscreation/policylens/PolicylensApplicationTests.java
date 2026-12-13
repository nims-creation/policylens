package io.github.nimscreation.policylens;

import com.google.genai.Client;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class PolicylensApplicationTests {

    @Test
    void chatClientUsesResolvedCredential(@Autowired Client client, @Autowired Environment environment) {
        String configured = environment.getRequiredProperty("spring.ai.google.genai.api-key").strip();
        // Avoid including either credential in assertion failure output.
        assertTrue(!configured.isBlank() && !configured.contains("${") && configured.equals(client.apiKey()),
                "Gemini client did not receive the configured credential");
    }
}
