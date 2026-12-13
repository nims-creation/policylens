package io.github.nimscreation.policylens.ai;

import com.google.genai.errors.ApiException;
import java.net.SocketTimeoutException;
import java.util.concurrent.TimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ResponseStatusException;

public final class ProviderFailure {
    private ProviderFailure() {}

    public static ResponseStatusException forPolicy(Throwable failure) {
        if (failure instanceof ResponseStatusException status) return status;
        Throwable cause = failure;
        for (int i = 0; i < 12 && cause != null; i++, cause = cause.getCause()) {
            int code = cause instanceof ApiException api ? api.code()
                    : cause instanceof WebClientResponseException http ? http.getStatusCode().value() : 0;
            if (code == 429) {
                return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "Policy service rate limit reached", failure);
            }
            if (code == 408 || code == 504 || cause instanceof TimeoutException
                    || cause instanceof SocketTimeoutException) {
                return new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "Policy service timed out", failure);
            }
        }
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Policy service unavailable", failure);
    }
}
