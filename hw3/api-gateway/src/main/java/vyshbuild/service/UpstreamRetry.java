package vyshbuild.service;

import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.io.EOFException;
import java.io.InterruptedIOException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.function.Supplier;

@Component
public class UpstreamRetry {
    private static final int MAX_ATTEMPTS = 3;

    private final Duration initialDelay;

    public UpstreamRetry() {
        this(Duration.ofMillis(200));
    }

    UpstreamRetry(Duration initialDelay) {
        this.initialDelay = initialDelay;
    }

    public <T> T execute(Supplier<T> operation) {
        for (int attempt = 1; ; attempt++) {
            try {
                return operation.get();
            } catch (RestClientException failure) {
                if (attempt == MAX_ATTEMPTS || !isTransient(failure) || Thread.currentThread().isInterrupted()) {
                    throw failure;
                }
                try {
                    Thread.sleep(initialDelay.multipliedBy(attempt));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    var cause = new InterruptedIOException("Retry interrupted");
                    cause.initCause(interrupted);
                    cause.addSuppressed(failure);
                    throw new ResourceAccessException("Upstream retry interrupted", cause);
                }
            }
        }
    }

    public static boolean isNetworkFailure(RestClientException failure) {
        Throwable cause = failure.getMostSpecificCause();
        return failure instanceof ResourceAccessException || cause instanceof SocketException
                || cause instanceof SocketTimeoutException || cause instanceof HttpTimeoutException
                || cause instanceof EOFException;
    }

    private boolean isTransient(RestClientException failure) {
        if (failure instanceof RestClientResponseException response) {
            return switch (response.getStatusCode().value()) {
                case 502, 503, 504 -> true;
                default -> false;
            };
        }
        return isNetworkFailure(failure);
    }
}
