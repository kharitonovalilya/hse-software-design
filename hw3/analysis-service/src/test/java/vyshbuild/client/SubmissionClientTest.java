package vyshbuild.client;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import vyshbuild.exception.SubmissionNotFoundException;
import vyshbuild.exception.SubmissionServiceException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SubmissionClientTest {
    private static final String BASE_URL = "http://submission.test";

    private final UUID submissionId = UUID.randomUUID();
    private final RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final SubmissionClient client = new SubmissionClient(builder.build());

    @AfterEach
    void verifyRequests() {
        server.verify();
    }

    @Test
    void passesSuccessfulResponseBodyToCallback() {
        byte[] expected = "artifact".getBytes(StandardCharsets.UTF_8);
        server.expect(requestTo(artifactUrl())).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(expected, MediaType.APPLICATION_OCTET_STREAM));

        byte[] actual = client.withArtifact(submissionId, content -> {
            try {
                return content.readAllBytes();
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        });

        assertArrayEquals(expected, actual);
    }

    @Test
    void throwsNotFoundFor404() {
        server.expect(requestTo(artifactUrl())).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThrows(SubmissionNotFoundException.class,
                () -> client.withArtifact(submissionId, content -> fail("Callback must not run")));
    }

    @Test
    void throwsServiceExceptionFor503() {
        server.expect(requestTo(artifactUrl())).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThrows(SubmissionServiceException.class,
                () -> client.withArtifact(submissionId, content -> fail("Callback must not run")));
    }

    private String artifactUrl() {
        return BASE_URL + "/submissions/" + submissionId + "/artifact";
    }
}
