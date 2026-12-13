package io.github.nimscreation.policylens.ai;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.retry.support.RetryTemplate;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "spring.ai.google.genai.vertex-ai", havingValue = "false", matchIfMissing = true)
public class GeminiConfiguration {
    // Spring AI owns synchronous chat retries. Disable the SDK retry loop, including for streams.
    @Bean
    Client googleGenAiClient(Environment environment) {
        String key = environment.getProperty("spring.ai.google.genai.api-key");
        if (key == null || key.isBlank() || key.contains("${")) {
            throw new IllegalStateException("Set SPRING_AI_GOOGLE_GENAI_API_KEY before starting PolicyLens");
        }
        return Client.builder().apiKey(key.strip()).httpOptions(httpOptions().build()).build();
    }

    static HttpOptions.Builder httpOptions() {
        return HttpOptions.builder().timeout(25000)
                .retryOptions(HttpRetryOptions.builder().attempts(1).build());
    }

    @Bean
    RetryTemplate geminiRetryTemplate() {
        return RetryTemplate.builder().maxAttempts(ProviderRetry.ATTEMPTS)
                .retryOn(ProviderRetry::transientFailure)
                .exponentialBackoff(1000, 2, 4000, true).build();
    }
}
