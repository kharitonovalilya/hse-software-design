package vyshmarket.payments.configuration;

public final class KafkaTopics {

    public static final String PAYMENT_REQUESTS = "orders.payment-requested";
    public static final String PAYMENT_RESULTS = "payments.results";
    public static final String DEAD_LETTER_SUFFIX = ".DLT";

    private KafkaTopics() {
    }

}
