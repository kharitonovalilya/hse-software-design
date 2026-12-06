package vyshbuild.client;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.time.Duration;

final class UpstreamHttp {
    private UpstreamHttp() {
    }

    static RestClient client(String baseUrl, Duration readTimeout) {
        var requestFactory = new SimpleClientHttpRequestFactory() {
            @Override
            protected void prepareConnection(HttpURLConnection connection, String method) throws IOException {
                super.prepareConnection(connection, method);
                connection.setInstanceFollowRedirects(false);
            }
        };
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        requestFactory.setReadTimeout(readTimeout);
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .defaultStatusHandler(status -> status.value() != 200, (request, response) -> requireOk(response))
                .build();
    }

    static <T> T requiredBody(RestClient.ResponseSpec response, Class<T> type) {
        return requireBody(response.body(type));
    }

    static <T> T requiredBody(RestClient.ResponseSpec response, ParameterizedTypeReference<T> type) {
        return requireBody(response.body(type));
    }

    private static <T> T requireBody(T body) {
        if (body == null) {
            throw new RestClientException("Upstream response body is missing");
        }
        return body;
    }

    static void requireOk(ClientHttpResponse response) throws IOException {
        var status = response.getStatusCode();
        if (status.value() != 200) {
            throw new RestClientResponseException("Unexpected upstream status", status, "", null, null, null);
        }
    }
}
