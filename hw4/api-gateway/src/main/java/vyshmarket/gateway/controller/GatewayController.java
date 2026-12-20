package vyshmarket.gateway.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.List;

@RestController
class GatewayController {

    private static final List<String> REQUEST_HEADERS = List.of(
            HttpHeaders.CONTENT_TYPE, HttpHeaders.ACCEPT, "Idempotency-Key"
    );
    private static final List<String> RESPONSE_HEADERS = List.of(HttpHeaders.CONTENT_TYPE, HttpHeaders.RETRY_AFTER);

    private final RestClient client;
    private final String ordersUrl;
    private final String paymentsUrl;

    GatewayController(RestClient client, @Value("${market.gateway.orders-url}") String ordersUrl,
                      @Value("${market.gateway.payments-url}") String paymentsUrl) {
        this.client = client;
        this.ordersUrl = ordersUrl;
        this.paymentsUrl = paymentsUrl;
    }

    @RequestMapping(path = "/users/{userId}/orders", method = {RequestMethod.POST, RequestMethod.GET})
    ResponseEntity<byte[]> orders(HttpServletRequest request, @RequestBody(required = false) byte[] body) {
        return forward(ordersUrl, request, body);
    }

    @RequestMapping(path = "/users/{userId}/orders/{orderId}/status", method = RequestMethod.GET)
    ResponseEntity<byte[]> orderStatus(HttpServletRequest request) {
        return forward(ordersUrl, request, null);
    }

    @RequestMapping(path = "/users/{userId}/accounts", method = RequestMethod.POST)
    ResponseEntity<byte[]> createAccount(HttpServletRequest request, @RequestBody(required = false) byte[] body) {
        return forward(paymentsUrl, request, body);
    }

    @RequestMapping(path = "/users/{userId}/accounts/{accountId}/deposits", method = RequestMethod.POST)
    ResponseEntity<byte[]> deposit(HttpServletRequest request, @RequestBody(required = false) byte[] body) {
        return forward(paymentsUrl, request, body);
    }

    @RequestMapping(path = "/users/{userId}/accounts/{accountId}", method = RequestMethod.GET)
    ResponseEntity<byte[]> balance(HttpServletRequest request) {
        return forward(paymentsUrl, request, null);
    }

    private ResponseEntity<byte[]> forward(String downstream, HttpServletRequest request, byte[] body) {
        String query = request.getQueryString() == null ? "" : "?" + request.getQueryString();
        URI uri = URI.create(downstream + request.getRequestURI() + query);
        var outgoing = client.method(HttpMethod.valueOf(request.getMethod())).uri(uri);
        REQUEST_HEADERS.forEach(name -> {
            var values = request.getHeaders(name);
            while (values.hasMoreElements()) {
                outgoing.header(name, values.nextElement());
            }
        });
        if (body != null) {
            outgoing.body(body);
        }

        return outgoing.exchange((sent, received) -> {
            var response = ResponseEntity.status(received.getStatusCode());
            RESPONSE_HEADERS.forEach(name -> {
                List<String> values = received.getHeaders().get(name);
                if (values != null) {
                    response.header(name, values.toArray(String[]::new));
                }
            });
            return response.body(received.getBody().readAllBytes());
        });
    }

}
