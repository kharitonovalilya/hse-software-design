package vyshmarket.gateway.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class GatewayControllerTest {

    private MockRestServiceServer downstream;
    private GatewayController controller;

    @BeforeEach
    void setUp() {
        var builder = RestClient.builder();
        downstream = MockRestServiceServer.bindTo(builder).build();
        controller = new GatewayController(builder.build(), "http://orders:8081", "http://payments:8082");
    }

    @Test
    void preservesOrderRequestAndAcceptedResponse() {
        String path = "/users/f4e5048b-f873-4569-8816-2a7f1320f95e/orders";
        String payload = "{\"amount\":100.00,\"description\":\"Наушники\"}";
        String key = "a50424cd-e059-4741-938e-11b3067d20bf";
        String receipt = "{\"orderId\":\"b25af88a-d698-463a-b9b7-bb278d478ddd\",\"status\":\"NEW\"}";
        var request = new MockHttpServletRequest("POST", path);
        request.setQueryString("source=demo");
        request.addHeader("Content-Type", "application/json");
        request.addHeader("Idempotency-Key", key);

        downstream.expect(requestTo("http://orders:8081" + path + "?source=demo"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Idempotency-Key", key))
                .andExpect(content().bytes(payload.getBytes(StandardCharsets.UTF_8)))
                .andRespond(withStatus(HttpStatus.ACCEPTED).body(receipt).contentType(MediaType.APPLICATION_JSON));

        var response = controller.orders(request, payload.getBytes(StandardCharsets.UTF_8));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(response.getBody()).isEqualTo(receipt.getBytes(StandardCharsets.UTF_8));
        downstream.verify();
    }

    @Test
    void passesThroughDownstreamProblemAndStatus() {
        String path = "/users/f4e5048b-f873-4569-8816-2a7f1320f95e/accounts/a50424cd-e059-4741-938e-11b3067d20bf";
        String problem = "{\"status\":404,\"detail\":\"Account not found\"}";
        downstream.expect(requestTo("http://payments:8082" + path))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND).body(problem).contentType(MediaType.APPLICATION_PROBLEM_JSON));

        var response = controller.balance(new MockHttpServletRequest("GET", path));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(response.getBody()).isEqualTo(problem.getBytes(StandardCharsets.UTF_8));
        downstream.verify();
    }

}
