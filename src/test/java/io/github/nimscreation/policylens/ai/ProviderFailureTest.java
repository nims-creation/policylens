package io.github.nimscreation.policylens.ai;

import com.google.genai.errors.ApiException;
import java.net.SocketTimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class ProviderFailureTest {
    @Test
    void reportsRateLimitAndTimeoutWithoutProviderBody() {
        var failure = ProviderFailure.forPolicy(new RuntimeException(new ApiException(429, "quota", "private")));
        assertEquals(429, failure.getStatusCode().value());
        assertFalse(failure.getReason().contains("private"));
        assertEquals(504, ProviderFailure.forPolicy(new SocketTimeoutException()).getStatusCode().value());
        assertEquals(502, ProviderFailure.forPolicy(new IllegalStateException()).getStatusCode().value());
        var missing = new ResponseStatusException(HttpStatus.NOT_FOUND);
        assertSame(missing, ProviderFailure.forPolicy(missing));
    }
}
