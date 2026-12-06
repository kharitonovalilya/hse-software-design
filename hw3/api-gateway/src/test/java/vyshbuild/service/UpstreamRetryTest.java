package vyshbuild.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UpstreamRetryTest {
    private final UpstreamRetry retry = new UpstreamRetry(Duration.ZERO);

    @Test
    void retriesTemporaryFailureAndReturnsSuccessfulResult() {
        var attempts = new AtomicInteger();

        String result = retry.execute(() -> {
            if (attempts.incrementAndGet() == 1) {
                throw new ResourceAccessException("Connection unavailable");
            }
            return "OK";
        });

        assertEquals("OK", result);
        assertEquals(2, attempts.get());
    }

    @Test
    void stopsAfterThreeFailedAttempts() {
        var attempts = new AtomicInteger();
        var failure = upstreamFailure(503);

        assertSame(failure, assertThrows(RestClientResponseException.class, () -> retry.execute(() -> {
            attempts.incrementAndGet();
            throw failure;
        })));
        assertEquals(3, attempts.get());
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 404, 409, 500})
    void doesNotRetryPermanentHttpErrors(int status) {
        var attempts = new AtomicInteger();
        var failure = upstreamFailure(status);

        assertSame(failure, assertThrows(RestClientResponseException.class, () -> retry.execute(() -> {
            attempts.incrementAndGet();
            throw failure;
        })));
        assertEquals(1, attempts.get());
    }

    private RestClientResponseException upstreamFailure(int status) {
        return new RestClientResponseException("Upstream error", status, "", null, null, null);
    }
}
