package vyshmarket.orders.adapter.in.kafka;

import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import vyshmarket.orders.application.exception.InvalidEventException;
import vyshmarket.orders.application.port.in.ApplyPaymentResult;
import vyshmarket.orders.configuration.KafkaTopics;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class PaymentResultListener {

    private final JsonMapper json;
    private final ApplyPaymentResult results;

    @KafkaListener(topics = KafkaTopics.PAYMENT_RESULTS)
    void receive(ConsumerRecord<byte[], byte[]> record, Acknowledgment acknowledgment) {
        PaymentResult event = read(record.value());
        if (event == null || event.eventId() == null || event.eventType() == null || event.orderId() == null
                || event.userId() == null || event.paymentId() == null || event.occurredAt() == null
                || record.key() == null
                || !event.orderId().toString().equals(new String(record.key(), StandardCharsets.UTF_8))) {
            throw new InvalidEventException("Invalid payment result envelope or Kafka key");
        }

        boolean paid;
        switch (event.eventType()) {
            case "ORDER_PAID" -> paid = true;
            case "ORDER_PAYMENT_FAILED" -> paid = false;
            default -> throw new InvalidEventException("Unknown payment result type: " + event.eventType());
        }
        if (paid ? event.reason() != null
                : !"ACCOUNT_NOT_FOUND".equals(event.reason()) && !"INSUFFICIENT_FUNDS".equals(event.reason())) {
            throw new InvalidEventException("Invalid payment failure reason");
        }

        results.apply(event.eventId(), event.orderId(), event.userId(), paid);
        acknowledgment.acknowledge();
    }

    private PaymentResult read(byte[] payload) {
        if (payload == null) {
            throw new InvalidEventException("Missing payment result payload");
        }
        try {
            return json.readValue(payload, PaymentResult.class);
        } catch (JacksonException exception) {
            throw new InvalidEventException("Invalid payment result JSON: " + exception.getClass().getSimpleName());
        }
    }

    private record PaymentResult(UUID eventId, String eventType, UUID orderId, UUID userId, UUID paymentId,
                                 String reason, Instant occurredAt) {
    }

}
