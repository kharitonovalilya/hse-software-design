package vyshbuild.client;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import vyshbuild.exception.SubmissionNotFoundException;
import vyshbuild.exception.SubmissionServiceException;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.time.Duration;
import java.util.UUID;
import java.util.function.Function;

@Component
public class SubmissionClient {
    private final RestClient restClient;

    @Autowired
    public SubmissionClient(@Value("${submission-service.url}") String baseUrl) {
        this(createRestClient(baseUrl));
    }

    SubmissionClient(RestClient restClient) {
        this.restClient = restClient;
    }

    public <T> T withArtifact(UUID submissionId, Function<InputStream, T> action) {
        try {
            return restClient.get()
                    .uri("/submissions/{submissionId}/artifact", submissionId)
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        if (status == 404) {
                            throw new SubmissionNotFoundException("Submission not found");
                        }
                        if (status != 200) {
                            throw new SubmissionServiceException("Unexpected Submission Service status: " + status);
                        }
                        return action.apply(response.getBody());
                    });
        } catch (ResourceAccessException exception) {
            throw new SubmissionServiceException("Could not retrieve the submission artifact", exception);
        }
    }

    private static RestClient createRestClient(String baseUrl) {
        var requestFactory = new SimpleClientHttpRequestFactory() {
            @Override
            protected void prepareConnection(HttpURLConnection connection, String method) throws IOException {
                super.prepareConnection(connection, method);
                connection.setInstanceFollowRedirects(false);
            }
        };
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        requestFactory.setReadTimeout(Duration.ofSeconds(15));
        return RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
    }
}
