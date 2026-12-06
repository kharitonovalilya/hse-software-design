package vyshbuild.client;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.RestClient;
import vyshbuild.controller.GatewayController;
import vyshbuild.dto.SubmissionResponse;
import vyshbuild.exception.GlobalExceptionHandler;
import vyshbuild.service.GatewayService;
import vyshbuild.service.UpstreamRetry;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AnalysisClientTest {
    @Test
    void emptyAnalysisResponseReturnsBadGatewayWithRecoveryDetails() throws Exception {
        UUID id = UUID.randomUUID();
        UUID key = UUID.randomUUID();
        String retryPath = "/submissions/" + id + "/report";
        String baseUrl = "http://analysis.test";
        RestClient.Builder builder = RestClient.builder().baseUrl(baseUrl);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(baseUrl + retryPath)).andExpect(method(HttpMethod.PUT))
                .andRespond(withStatus(HttpStatus.OK));

        SubmissionClient submissions = mock(SubmissionClient.class);
        when(submissions.createSubmission(eq("student"), eq(1L), any(), eq(key)))
                .thenReturn(new SubmissionResponse(id, "student", 1L, Instant.EPOCH, null));

        var service = new GatewayService(submissions, new AnalysisClient(builder.build()), new UpstreamRetry());
        var mvc = MockMvcBuilders.standaloneSetup(new GatewayController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mvc.perform(multipart("/submissions")
                        .file(new MockMultipartFile("file", "project.zip", "application/zip", new byte[0]))
                        .param("studentId", "student")
                        .param("assignmentId", "1")
                        .header("Idempotency-Key", key.toString()))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.submissionId").value(id.toString()))
                .andExpect(jsonPath("$.retryMethod").value("PUT"))
                .andExpect(jsonPath("$.retryPath").value(retryPath));
        server.verify();
    }
}
