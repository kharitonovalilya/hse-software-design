package vyshbuild.client;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;
import vyshbuild.dto.SubmissionResponse;

import java.io.InputStream;
import java.io.PushbackInputStream;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

@Component
public class SubmissionClient {
    private static final String ASSIGNMENT_SUBMISSIONS = "/assignments/{assignmentId}/submissions";
    private static final ParameterizedTypeReference<List<SubmissionResponse>> SUBMISSIONS =
            new ParameterizedTypeReference<>() {};

    private final RestClient restClient;

    @Autowired
    public SubmissionClient(@Value("${submission-service.url}") String baseUrl) {
        this(UpstreamHttp.client(baseUrl, Duration.ofSeconds(15)));
    }

    SubmissionClient(RestClient restClient) {
        this.restClient = restClient;
    }

    public SubmissionResponse createSubmission(String studentId, Long assignmentId, MultipartFile file,
                                               UUID idempotencyKey) {
        var parts = new LinkedMultiValueMap<String, Object>();
        parts.add("studentId", studentId);
        parts.add("assignmentId", assignmentId.toString());
        parts.add("file", file.getResource());
        var response = restClient.post()
                .uri("/submissions")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .header("Idempotency-Key", idempotencyKey.toString())
                .body(parts)
                .retrieve();
        return UpstreamHttp.requiredBody(response, SubmissionResponse.class);
    }

    public SubmissionResponse getSubmission(UUID submissionId) {
        var response = restClient.get()
                .uri("/submissions/{id}", submissionId)
                .retrieve();
        return UpstreamHttp.requiredBody(response, SubmissionResponse.class);
    }

    public List<SubmissionResponse> getAssignmentSubmissions(Long assignmentId) {
        var response = restClient.get().uri(ASSIGNMENT_SUBMISSIONS, assignmentId).retrieve();
        return UpstreamHttp.requiredBody(response, SUBMISSIONS);
    }

    public List<SubmissionResponse> getStudentSubmissions(Long assignmentId, String studentId) {
        var response = restClient.get()
                .uri(ASSIGNMENT_SUBMISSIONS + "?studentId={studentId}", assignmentId, studentId)
                .retrieve();
        return UpstreamHttp.requiredBody(response, SUBMISSIONS);
    }

    public SubmissionResponse getLatestSubmission(Long assignmentId, String studentId) {
        var response = restClient.get()
                .uri(ASSIGNMENT_SUBMISSIONS + "/latest?studentId={studentId}", assignmentId, studentId)
                .retrieve();
        return UpstreamHttp.requiredBody(response, SubmissionResponse.class);
    }

    public void downloadArtifact(UUID submissionId, BiConsumer<HttpHeaders, InputStream> write) {
        restClient.get().uri("/submissions/{id}/artifact", submissionId).exchange((request, response) -> {
            UpstreamHttp.requireOk(response);
            var body = new PushbackInputStream(response.getBody());
            int firstByte = body.read();
            if (firstByte != -1) {
                body.unread(firstByte);
            }
            write.accept(response.getHeaders(), body);
            return null;
        });
    }
}
