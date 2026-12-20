package vyshmarket.orders;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.util.AopTestUtils;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vyshmarket.orders.application.port.in.Orders;
import vyshmarket.orders.application.port.in.PublishOutbox;
import vyshmarket.orders.application.port.out.OrderRepository;
import vyshmarket.orders.application.port.out.Outbox;
import vyshmarket.orders.domain.model.Order;
import vyshmarket.orders.domain.model.OrderStatus;
import vyshmarket.orders.domain.model.Price;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.spy;

@Testcontainers
class OrderIntegrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.2.0");

    private static ConfigurableApplicationContext context;

    @BeforeAll
    static void startApplication() {
        context = new SpringApplicationBuilder(OrdersApplication.class)
                .initializers(application -> application.getBeanFactory().addBeanPostProcessor(new BeanPostProcessor() {
                    @Override
                    public Object postProcessBeforeInitialization(Object bean, String beanName) {
                        return bean instanceof Outbox || bean instanceof OrderRepository ? spy(bean) : bean;
                    }
                }))
                .run("--server.port=0", "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                        "--spring.datasource.username=" + POSTGRES.getUsername(),
                        "--spring.datasource.password=" + POSTGRES.getPassword(),
                        "--spring.kafka.bootstrap-servers=" + KAFKA.getBootstrapServers(),
                        "--market.outbox.enabled=false", "--market.kafka.retry-delay=100ms");
    }

    @AfterAll
    static void stopApplication() {
        if (context != null) {
            context.close();
        }
    }

    @BeforeEach
    void prepareTest() {
        context.getAutowireCapableBeanFactory().autowireBean(this);
        outbox = AopTestUtils.getUltimateTargetObject(context.getBean(Outbox.class));
        orderRepository = AopTestUtils.getUltimateTargetObject(context.getBean(OrderRepository.class));
        reset(outbox, orderRepository);
        jdbc.sql("DELETE FROM outbox").update();
    }

    @Autowired
    private Orders orders;

    @Autowired
    private PublishOutbox publisher;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private KafkaTemplate<byte[], byte[]> kafka;

    @Autowired
    private JsonMapper json;

    private Outbox outbox;

    private OrderRepository orderRepository;

    @LocalServerPort
    private int port;

    @Test
    void createsOrderAndOutboxAtomicallyAndValidatesHttpOwnership() throws Exception {
        UUID user = UUID.randomUUID();
        String path = "/users/" + user + "/orders";
        assertThat(http("GET", path, null).body()).isEqualTo("[]");
        assertThat(http("POST", path, "{\"amount\": 0.001, \"description\": \"Наушники\"}").statusCode())
                .isEqualTo(400);
        assertThat(http("POST", path, "{\"amount\": 0, \"description\": \" \"}").statusCode()).isEqualTo(400);

        var created = http("POST", path, "{\"amount\": 0.000, \"description\": \"Наушники\"}");
        assertThat(created.statusCode()).isEqualTo(202);
        JsonNode response = json.readTree(created.body());
        UUID order = UUID.fromString(response.get("orderId").asString());
        assertThat(response.get("status").asString()).isEqualTo("NEW");
        assertThat(http("GET", path + "/" + order + "/status", null).body()).isEqualTo(created.body());
        assertThat(json.readTree(http("GET", path, null).body()).get(0).get("orderId").asString())
                .isEqualTo(order.toString());
        assertThat(http("GET", "/users/" + UUID.randomUUID() + "/orders/" + order + "/status", null)
                .statusCode()).isEqualTo(404);

        JsonNode event = json.readTree(jdbc.sql("SELECT payload::text FROM outbox WHERE aggregate_id = ?")
                .param(order).query(String.class).single());
        assertThat(event.get("eventType").asString()).isEqualTo("PAYMENT_REQUESTED");
        assertThat(event.get("userId").asString()).isEqualTo(user.toString());
        assertThat(event.get("amount").decimalValue()).isEqualByComparingTo("0");
        assertThat(Instant.parse(event.get("occurredAt").asString())).isBeforeOrEqualTo(Instant.now());
    }

    @Test
    void concurrentRequestsWithSameKeyCreateOneOrderAndReplayTheAcceptedResponse() throws Exception {
        UUID user = UUID.randomUUID();
        UUID key = UUID.randomUUID();
        String path = "/users/" + user + "/orders";
        var start = new CyclicBarrier(2);
        String accepted;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return http("POST", path, "{\"amount\": 10, \"description\": \"Наушники\"}", key);
            });
            var b = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return http("POST", path, "{\"amount\": 10.00, \"description\": \"Наушники\"}", key);
            });
            var first = a.get(10, TimeUnit.SECONDS);
            var second = b.get(10, TimeUnit.SECONDS);
            assertThat(first.statusCode()).isEqualTo(202);
            assertThat(second.statusCode()).isEqualTo(202);
            accepted = first.body();
            assertThat(second.body()).isEqualTo(accepted);
        }

        UUID orderId = UUID.fromString(json.readTree(accepted).get("orderId").asString());
        assertThat(jdbc.sql("SELECT count(*) FROM outbox WHERE aggregate_id = ?")
                .param(orderId).query(Integer.class).single()).isEqualTo(1);
        assertThat(json.readTree(http("GET", path, null).body()).size()).isEqualTo(1);
        assertThat(http("POST", path, "{\"amount\": 11, \"description\": \"Наушники\"}", key).statusCode())
                .isEqualTo(409);

        sendResult(UUID.randomUUID(), orders.get(user, orderId), "ORDER_PAID", null, 0);
        await().atMost(Duration.ofSeconds(10)).until(() -> orders.get(user, orderId).getStatus() == OrderStatus.FINISHED);
        assertThat(http("POST", path, "{\"amount\": 10, \"description\": \"Наушники\"}", key).body())
                .isEqualTo(accepted);
    }

    @Test
    void consumesMatchingResultsAndIgnoresRepeatedDelivery() throws Exception {
        Order paid = createOrder();
        Order unpaid = createOrder();
        UUID paidEvent = UUID.randomUUID();
        UUID newPaidEvent = UUID.randomUUID();
        sendResult(paidEvent, paid, "ORDER_PAID", null, 0);
        sendResult(paidEvent, paid, "ORDER_PAID", null, 0);
        sendResult(newPaidEvent, paid, "ORDER_PAID", null, 0);
        sendResult(UUID.randomUUID(), unpaid, "ORDER_PAYMENT_FAILED", "INSUFFICIENT_FUNDS", 1);

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            assertThat(orders.get(paid.getUserId(), paid.getId()).getStatus()).isEqualTo(OrderStatus.FINISHED);
            assertThat(orders.get(unpaid.getUserId(), unpaid.getId()).getStatus()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(inboxCount(newPaidEvent)).isEqualTo(1);
        });
        assertThat(jdbc.sql("SELECT version FROM orders WHERE id = ?").param(paid.getId()).query(Long.class).single())
                .isEqualTo(1);
    }

    @Test
    void sendsMalformedAndContradictoryResultsToDltAndContinuesThePartition() throws Exception {
        Order first = createOrder();
        Order following = createOrder();
        UUID invalid = UUID.randomUUID();
        UUID incorrectOwner = UUID.randomUUID();
        Order foreign = Order.restore(first.getId(), UUID.randomUUID(), first.getPrice(),
                first.getDescription(), OrderStatus.NEW);
        sendResult(incorrectOwner, foreign, "ORDER_PAID", null, 0);
        sendResult(UUID.randomUUID(), first, "ORDER_PAID", null, 0);
        sendResult(invalid, first, "ORDER_PAYMENT_FAILED", "ACCOUNT_NOT_FOUND", 0);
        kafka.send("payments.results", 0, bytes(first.getId().toString()), bytes("{not json"))
                .get(10, TimeUnit.SECONDS);
        sendResult(UUID.randomUUID(), following, "ORDER_PAID", null, 0);

        List<ConsumerRecord<String, String>> quarantined = read("payments.results.DLT", 3,
                record -> first.getId().toString().equals(record.key()));
        assertThat(quarantined).hasSize(3).allSatisfy(record -> {
            assertThat(record.headers().lastHeader("kafka_dlt-original-topic")).isNotNull();
        });
        assertThat(quarantined).anySatisfy(record -> assertThat(record.value()).contains(invalid.toString()));
        assertThat(quarantined).anySatisfy(record -> assertThat(record.value()).isEqualTo("{not json"));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(orders.get(following.getUserId(), following.getId()).getStatus()).isEqualTo(OrderStatus.FINISHED);
        });
        assertThat(orders.get(first.getUserId(), first.getId()).getStatus()).isEqualTo(OrderStatus.FINISHED);
        assertThat(inboxCount(invalid)).isZero();
        assertThat(inboxCount(incorrectOwner)).isZero();
    }

    @Test
    void rechecksTerminalStateAfterConcurrentResultsReadTheSameVersion() throws Exception {
        Order order = createOrder();
        var barrier = new CyclicBarrier(2);
        var attempts = new AtomicInteger();
        doAnswer(invocation -> {
            Object value = invocation.callRealMethod();
            if (attempts.incrementAndGet() <= 2) {
                barrier.await(10, TimeUnit.SECONDS);
            }
            return value;
        }).when(orderRepository).findById(order.getId());
        UUID success = UUID.randomUUID();
        UUID failure = UUID.randomUUID();
        sendResult(success, order, "ORDER_PAID", null, 0);
        sendResult(failure, order, "ORDER_PAYMENT_FAILED", "ACCOUNT_NOT_FOUND", 1);

        var dead = read("payments.results.DLT", 1, record -> order.getId().toString().equals(record.key()));
        assertThat(dead).hasSize(1);
        UUID discarded = UUID.fromString(json.readTree(dead.getFirst().value()).get("eventId").asString());
        assertThat(inboxCount(discarded)).isZero();
        assertThat(attempts.get()).isGreaterThanOrEqualTo(3);
        OrderStatus expected = discarded.equals(failure) ? OrderStatus.FINISHED : OrderStatus.CANCELLED;
        assertThat(orders.get(order.getUserId(), order.getId()).getStatus()).isEqualTo(expected);
    }

    @Test
    void retriesAfterKafkaReturnsAndKeepsTheOriginalEventIdAfterRepublishing() {
        var docker = DockerClientFactory.instance().client();
        String broker = KAFKA.getContainerId();
        Order order;
        UUID eventId;
        docker.pauseContainerCmd(broker).exec();
        try {
            order = createOrder();
            eventId = jdbc.sql("SELECT id FROM outbox WHERE aggregate_id = ?")
                    .param(order.getId()).query(UUID.class).single();
            assertThatThrownBy(publisher::publishNext).isInstanceOf(RuntimeException.class);
            assertThat(isPublished(eventId)).isFalse();
        } finally {
            docker.unpauseContainerCmd(broker).exec();
        }

        doThrow(new IllegalStateException("Simulated crash after broker acknowledgement"))
                .when(outbox).markPublished(eq(eventId), any(Instant.class));
        assertThatThrownBy(publisher::publishNext).hasMessageContaining("Simulated crash");
        assertThat(isPublished(eventId)).isFalse();

        doCallRealMethod().when(outbox).markPublished(eq(eventId), any(Instant.class));
        assertThat(publisher.publishNext()).isTrue();
        assertThat(isPublished(eventId)).isTrue();
        var duplicate = read("orders.payment-requested", 2, record -> order.getId().toString().equals(record.key()));
        assertThat(duplicate).hasSize(2).allSatisfy(record -> {
            assertThat(json.readTree(record.value()).get("eventId").asString()).isEqualTo(eventId.toString());
        });
        assertThat(duplicate.get(0).value()).isEqualTo(duplicate.get(1).value());
    }

    private boolean isPublished(UUID eventId) {
        return jdbc.sql("SELECT published_at IS NOT NULL FROM outbox WHERE id = ?")
                .param(eventId).query(Boolean.class).single();
    }

    private int inboxCount(UUID eventId) {
        return jdbc.sql("SELECT count(*) FROM inbox WHERE event_id = ?")
                .param(eventId).query(Integer.class).single();
    }

    private Order createOrder() {
        return orders.create(UUID.randomUUID(), new Price(BigDecimal.TEN), "Тестовый заказ", null);
    }

    private void sendResult(UUID eventId, Order order, String type, String reason, int partition) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("eventId", eventId, "eventType", type,
                "orderId", order.getId(), "userId", order.getUserId(), "paymentId", UUID.randomUUID(),
                "occurredAt", Instant.now().toString()));
        if (reason != null) {
            body.put("reason", reason);
        }
        kafka.send("payments.results", partition, bytes(order.getId().toString()), json.writeValueAsBytes(body))
                .get(10, TimeUnit.SECONDS);
    }

    private List<ConsumerRecord<String, String>> read(String topic, int expected,
                                                       Predicate<ConsumerRecord<String, String>> filter) {
        var configuration = Map.<String, Object>of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, UUID.randomUUID().toString(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false
        );
        List<ConsumerRecord<String, String>> matching = new ArrayList<>();
        try (var consumer = new KafkaConsumer<>(configuration, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(topic));
            Instant deadline = Instant.now().plusSeconds(20);
            while (matching.size() < expected && Instant.now().isBefore(deadline)) {
                for (var record : consumer.poll(Duration.ofMillis(300))) {
                    if (filter.test(record)) {
                        matching.add(record);
                    }
                }
            }
        }
        return matching;
    }

    private HttpResponse<String> http(String method, String path, String body) throws Exception {
        return http(method, path, body, null);
    }

    private HttpResponse<String> http(String method, String path, String body, UUID key) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (key != null) {
            request.header("Idempotency-Key", key.toString());
        }
        try (var client = HttpClient.newHttpClient()) {
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

}
