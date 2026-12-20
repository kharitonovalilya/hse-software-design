package vyshmarket.payments;

import jakarta.persistence.EntityManager;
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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;
import vyshmarket.payments.application.exception.ConcurrentPaymentException;
import vyshmarket.payments.application.port.in.Accounts;
import vyshmarket.payments.application.port.in.PayOrder;
import vyshmarket.payments.application.port.out.AccountRepository;
import vyshmarket.payments.application.port.out.PaymentResults;
import vyshmarket.payments.domain.model.Account;
import vyshmarket.payments.domain.model.Money;
import vyshmarket.payments.domain.model.Payment;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.spy;

@Testcontainers
class PaymentIntegrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.2.0");

    private static ConfigurableApplicationContext context;

    @BeforeAll
    static void startApplication() {
        context = new SpringApplicationBuilder(PaymentsApplication.class)
                .initializers(application -> application.getBeanFactory().addBeanPostProcessor(new BeanPostProcessor() {
                    @Override
                    public Object postProcessBeforeInitialization(Object bean, String beanName) {
                        return bean instanceof AccountRepository || bean instanceof PaymentResults ? spy(bean) : bean;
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
        accountRepository = AopTestUtils.getUltimateTargetObject(context.getBean(AccountRepository.class));
        results = AopTestUtils.getUltimateTargetObject(context.getBean(PaymentResults.class));
        reset(accountRepository, results);
    }

    @Autowired
    private Accounts accounts;

    @Autowired
    private PayOrder payOrder;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private KafkaTemplate<byte[], byte[]> kafka;

    @Autowired
    private JsonMapper json;

    private AccountRepository accountRepository;

    private PaymentResults results;

    @LocalServerPort
    private int port;

    @Test
    void createsDepositsAndReadsThroughHttpWithOwnershipAndValidation() throws Exception {
        UUID user = UUID.randomUUID();
        String path = "/users/" + user + "/accounts";

        var created = http("POST", path, null);
        assertThat(created.statusCode()).isEqualTo(201);
        var account = json.readTree(created.body());
        UUID id = UUID.fromString(account.get("accountId").asString());
        assertThat(account.get("balance").decimalValue()).isEqualByComparingTo("0");
        assertThat(http("POST", path, null).statusCode()).isEqualTo(409);

        String deposit = path + "/" + id + "/deposits";
        assertThat(http("POST", deposit, "{\"amount\": 0}").statusCode()).isEqualTo(400);
        assertThat(http("POST", deposit, "{\"amount\": 1.001}").statusCode()).isEqualTo(400);
        var funded = http("POST", deposit, "{\"amount\": 1000.000}");
        assertThat(funded.statusCode()).isEqualTo(200);
        assertThat(json.readTree(funded.body()).get("balance").decimalValue()).isEqualByComparingTo("1000");
        assertThat(http("GET", path + "/" + id, null).body()).isEqualTo(funded.body());

        String foreign = "/users/" + UUID.randomUUID() + "/accounts/" + id;
        assertThat(http("GET", foreign, null).statusCode()).isEqualTo(404);
        assertThat(http("POST", foreign + "/deposits", "{\"amount\": 1}").statusCode()).isEqualTo(404);
    }

    @Test
    void concurrentAccountCreationProducesOneAccount() throws Exception {
        UUID user = UUID.randomUUID();
        String path = "/users/" + user + "/accounts";
        var codes = concurrent(() -> http("POST", path, null).statusCode(),
                () -> http("POST", path, null).statusCode());
        assertThat(codes).containsExactlyInAnyOrder(201, 409);
        assertThat(count("SELECT count(*) FROM accounts WHERE user_id = ?", user)).isEqualTo(1);
    }

    @Test
    void concurrentRequestsWithSameKeyReturnTheOriginalDepositReceipt() throws Exception {
        Account account = funded("50");
        UUID key = UUID.randomUUID();
        String path = "/users/" + account.getUserId() + "/accounts/" + account.getId() + "/deposits";
        var receipts = concurrent(() -> http("POST", path, "{\"amount\": 25}", key),
                () -> http("POST", path, "{\"amount\": 25.00}", key));

        assertThat(receipts).allSatisfy(response -> {
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(json.readTree(response.body()).get("balance").decimalValue()).isEqualByComparingTo("75");
        });
        assertThat(balance(account)).isEqualByComparingTo("75");
        assertThat(http("POST", path, "{\"amount\": 26}", key).statusCode()).isEqualTo(409);

        accounts.deposit(account.getUserId(), account.getId(), money("10"), null);
        assertThat(http("POST", path, "{\"amount\": 25.000}", key).body()).isEqualTo(receipts.getFirst().body());
        assertThat(balance(account)).isEqualByComparingTo("85");
    }

    @Test
    void repeatedKafkaRequestWithSameOrDifferentEventIdChargesOnce() throws Exception {
        Account account = funded("50");
        UUID order = UUID.randomUUID();
        UUID firstEvent = UUID.randomUUID();
        UUID secondEvent = UUID.randomUUID();

        send(firstEvent, order, account.getUserId(), "30", 0);
        send(firstEvent, order, account.getUserId(), "30", 0);
        send(secondEvent, order, account.getUserId(), "30.000", 0);

        await().atMost(Duration.ofSeconds(15)).until(() -> count("SELECT count(*) FROM inbox WHERE event_id = ?",
                secondEvent) == 1);
        assertThat(balance(account)).isEqualByComparingTo("20");
        assertThat(count("SELECT count(*) FROM payments WHERE order_id = ?", order)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM outbox WHERE aggregate_id = ?", order)).isEqualTo(1);
        assertThat(result(order)).isEqualTo("ORDER_PAID");
    }

    @Test
    void recordsMissingAccountAndInsufficientFundsAsFinalOutcomes() {
        UUID missing = UUID.randomUUID();
        UUID noAccountOrder = UUID.randomUUID();
        payOrder.pay(UUID.randomUUID(), noAccountOrder, missing, money("0"));
        assertThat(reason(noAccountOrder)).isEqualTo("ACCOUNT_NOT_FOUND");

        Account account = funded("5");
        UUID order = UUID.randomUUID();
        payOrder.pay(UUID.randomUUID(), order, account.getUserId(), money("6"));
        accounts.deposit(account.getUserId(), account.getId(), money("10"), null);
        payOrder.pay(UUID.randomUUID(), order, account.getUserId(), money("6"));
        assertThat(reason(order)).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(result(order)).isEqualTo("ORDER_PAYMENT_FAILED");
        assertThat(balance(account)).isEqualByComparingTo("15");
        assertThat(count("SELECT count(*) FROM outbox WHERE aggregate_id = ?", order)).isEqualTo(1);
    }

    @Test
    void paysZeroForExistingAccount() {
        Account account = accounts.create(UUID.randomUUID());
        UUID order = UUID.randomUUID();
        payOrder.pay(UUID.randomUUID(), order, account.getUserId(), money("0"));
        assertThat(result(order)).isEqualTo("ORDER_PAID");
        assertThat(balance(account)).isEqualByComparingTo("0");
    }

    @Test
    void kafkaRetriesInNewTransactionAfterOptimisticLockConflict() throws Exception {
        Account account = funded("100");
        UUID firstOrder = UUID.randomUUID();
        UUID secondOrder = UUID.randomUUID();
        AtomicInteger reads = new AtomicInteger();
        var barrier = new CyclicBarrier(2);
        doAnswer(invocation -> {
            Object value = invocation.callRealMethod();
            if (reads.incrementAndGet() <= 2) {
                barrier.await(10, TimeUnit.SECONDS);
            }
            return value;
        }).when(accountRepository).findByUserId(account.getUserId());

        send(UUID.randomUUID(), firstOrder, account.getUserId(), "70", 0);
        send(UUID.randomUUID(), secondOrder, account.getUserId(), "60", 1);

        await().atMost(Duration.ofSeconds(25)).untilAsserted(() -> {
            assertThat(result(firstOrder)).isNotNull();
            assertThat(result(secondOrder)).isNotNull();
        });
        assertThat(reads.get()).isGreaterThanOrEqualTo(3);
        assertThat(java.util.List.of(result(firstOrder), result(secondOrder)))
                .containsExactlyInAnyOrder("ORDER_PAID", "ORDER_PAYMENT_FAILED");
        assertThat(balance(account)).isEqualByComparingTo(result(firstOrder).equals("ORDER_PAID") ? "30" : "40");
    }

    @Test
    void depositRetriesOnTheSameVersionReadByPayment() throws Exception {
        Account account = funded("100");
        UUID order = UUID.randomUUID();
        var barrier = new CyclicBarrier(2);
        var depositReads = new AtomicInteger();
        var paymentCommitted = new java.util.concurrent.CountDownLatch(1);
        doAnswer(invocation -> {
            Object value = invocation.callRealMethod();
            if (depositReads.incrementAndGet() == 1) {
                barrier.await(10, TimeUnit.SECONDS);
                assertThat(paymentCommitted.await(10, TimeUnit.SECONDS)).isTrue();
            }
            return value;
        }).when(accountRepository).findById(account.getId());
        doAnswer(invocation -> {
            Object value = invocation.callRealMethod();
            barrier.await(10, TimeUnit.SECONDS);
            return value;
        }).when(accountRepository).findByUserId(account.getUserId());

        concurrent(() -> accounts.deposit(account.getUserId(), account.getId(), money("15"), null),
                () -> {
                    payOrder.pay(UUID.randomUUID(), order, account.getUserId(), money("40"));
                    paymentCommitted.countDown();
                    return account;
                });

        assertThat(depositReads.get()).isEqualTo(2);
        assertThat(result(order)).isEqualTo("ORDER_PAID");
        assertThat(balance(account)).isEqualByComparingTo("75");
    }

    @Test
    void concurrentPaymentsForSameOrderRollbackTheLosingTransaction() throws Exception {
        Account account = funded("100");
        UUID order = UUID.randomUUID();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        var barrier = new CyclicBarrier(2);
        doAnswer(invocation -> {
            Object value = invocation.callRealMethod();
            barrier.await(10, TimeUnit.SECONDS);
            return value;
        }).when(accountRepository).findByUserId(account.getUserId());

        var completed = concurrent(() -> attemptPayment(first, order, account),
                () -> attemptPayment(second, order, account));
        assertThat(completed).containsExactlyInAnyOrder(true, false);
        assertThat(count("SELECT count(*) FROM payments WHERE order_id = ?", order)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM outbox WHERE aggregate_id = ?", order)).isEqualTo(1);
        assertThat(balance(account)).isEqualByComparingTo("70");
        UUID missing = completed.getFirst() ? second : first;
        assertThat(count("SELECT count(*) FROM inbox WHERE event_id = ?", missing)).isZero();

        payOrder.pay(missing, order, account.getUserId(), money("30"));
        assertThat(balance(account)).isEqualByComparingTo("70");
        assertThat(count("SELECT count(*) FROM inbox WHERE event_id = ?", missing)).isEqualTo(1);
    }

    @Test
    void rollsBackInboxAccountPaymentAndOutboxTogether() {
        Account account = funded("100");
        UUID order = UUID.randomUUID();
        UUID event = UUID.randomUUID();
        doAnswer(invocation -> {
            invocation.callRealMethod();
            entityManager.flush();
            throw new IllegalStateException("Simulated failure after outbox insert and account flush");
        }).when(results).enqueue(any(Payment.class));

        assertThatThrownBy(() -> payOrder.pay(event, order, account.getUserId(), money("30")))
                .isInstanceOf(IllegalStateException.class);
        assertThat(count("SELECT count(*) FROM inbox WHERE event_id = ?", event)).isZero();
        assertThat(count("SELECT count(*) FROM payments WHERE order_id = ?", order)).isZero();
        assertThat(count("SELECT count(*) FROM outbox WHERE aggregate_id = ?", order)).isZero();
        assertThat(balance(account)).isEqualByComparingTo("100");

        doAnswer(invocation -> invocation.callRealMethod()).when(results).enqueue(any(Payment.class));
        payOrder.pay(event, order, account.getUserId(), money("30"));
        assertThat(result(order)).isEqualTo("ORDER_PAID");
        assertThat(balance(account)).isEqualByComparingTo("70");
    }

    private boolean attemptPayment(UUID eventId, UUID order, Account account) {
        try {
            payOrder.pay(eventId, order, account.getUserId(), money("30"));
            return true;
        } catch (ConcurrentPaymentException exception) {
            return false;
        }
    }

    private <T> java.util.List<T> concurrent(Callable<T> first, Callable<T> second) throws Exception {
        var start = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return first.call();
            });
            var b = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return second.call();
            });
            return java.util.List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
        }
    }

    private void send(UUID event, UUID order, UUID user, String amount, int partition) throws Exception {
        var body = Map.of("eventId", event, "eventType", "PAYMENT_REQUESTED", "orderId", order,
                "userId", user, "amount", new BigDecimal(amount), "occurredAt", Instant.now().toString());
        kafka.send("orders.payment-requested", partition, order.toString().getBytes(StandardCharsets.UTF_8),
                json.writeValueAsBytes(body)).get(10, TimeUnit.SECONDS);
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

    private Account funded(String amount) {
        Account account = accounts.create(UUID.randomUUID());
        return accounts.deposit(account.getUserId(), account.getId(), money(amount), null);
    }

    private BigDecimal balance(Account account) {
        return accounts.get(account.getUserId(), account.getId()).getBalance().amount();
    }

    private long count(String sql, UUID id) {
        return jdbc.sql(sql).param(id).query(Long.class).single();
    }

    private String reason(UUID order) {
        return jdbc.sql("SELECT failure_reason FROM payments WHERE order_id = ?")
                .param(order).query(String.class).single();
    }

    private String result(UUID order) {
        return jdbc.sql("SELECT event_type FROM outbox WHERE aggregate_id = ?")
                .param(order).query(String.class).optional().orElse(null);
    }

    private static Money money(String amount) {
        return new Money(new BigDecimal(amount));
    }

}
