package vyshbuild.client;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SubmissionClientTest {
    private static final String BASE_URL = "http://submission.test";

    @Test
    void sendsTheSameMultipartFieldsFilenameAndKeyOnBothAttempts() {
        var builder = RestClient.builder().baseUrl(BASE_URL);
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new SubmissionClient(builder.build());
        byte[] bytes = {1, 0, 3};
        var file = new MockMultipartFile("file", "project.zip", "application/zip", bytes);
        UUID key = UUID.randomUUID();
        UUID submissionId = UUID.randomUUID();
        var expectedParts = new LinkedMultiValueMap<String, Object>();
        expectedParts.add("studentId", "student");
        expectedParts.add("assignmentId", "42");
        expectedParts.add("file", new ByteArrayResource(bytes));

        for (var response : List.of(
                withStatus(HttpStatus.SERVICE_UNAVAILABLE),
                withSuccess("{\"id\":\"" + submissionId + "\"}", MediaType.APPLICATION_JSON))) {
            server.expect(requestTo(BASE_URL + "/submissions"))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header("Idempotency-Key", key.toString()))
                    .andExpect(content().multipartData(expectedParts))
                    .andExpect(request -> assertTrue(((MockClientHttpRequest) request)
                            .getBodyAsString(StandardCharsets.ISO_8859_1).contains("filename=\"project.zip\"")))
                    .andRespond(response);
        }

        assertThrows(RestClientResponseException.class, () -> client.createSubmission("student", 42L, file, key));
        assertEquals(submissionId, client.createSubmission("student", 42L, file, key).id());
        server.verify();
    }
}
