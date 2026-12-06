package vyshbuild.client;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import vyshbuild.dto.BuildReportResponse;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Component
public class AnalysisClient {
    private static final String REPORT_PATH = "/submissions/{id}/report";
    private static final ParameterizedTypeReference<List<BuildReportResponse>> REPORTS =
            new ParameterizedTypeReference<>() {};

    private final RestClient restClient;

    @Autowired
    public AnalysisClient(@Value("${analysis-service.url}") String baseUrl) {
        this(UpstreamHttp.client(baseUrl, Duration.ofSeconds(45)));
    }

    AnalysisClient(RestClient restClient) {
        this.restClient = restClient;
    }

    public BuildReportResponse createReport(UUID submissionId) {
        var response = restClient.put().uri(REPORT_PATH, submissionId).retrieve();
        return UpstreamHttp.requiredBody(response, BuildReportResponse.class);
    }

    public BuildReportResponse getReport(UUID submissionId) {
        var response = restClient.get().uri(REPORT_PATH, submissionId).retrieve();
        return UpstreamHttp.requiredBody(response, BuildReportResponse.class);
    }

    public List<BuildReportResponse> getReports(List<UUID> submissionIds) {
        var response = restClient.post()
                .uri("/reports/batch")
                .contentType(MediaType.APPLICATION_JSON)
                .body(submissionIds)
                .retrieve();
        return UpstreamHttp.requiredBody(response, REPORTS);
    }
}
