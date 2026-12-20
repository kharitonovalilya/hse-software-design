package vyshmarket.payments.adapter.in.kafka;

import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import vyshmarket.payments.application.exception.InvalidEventException;
import vyshmarket.payments.application.port.in.PayOrder;
import vyshmarket.payments.configuration.KafkaTopics;
import vyshmarket.payments.domain.model.Money;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class PaymentRequestListener {

    private final JsonMapper json;
    private final PayOrder payments;

    @KafkaListener(topics = KafkaTopics.PAYMENT_REQUESTS)
    void receive(ConsumerRecord<byte[], byte[]> record, Acknowledgment acknowledgment) {
        PaymentRequested event = read(record.value());
        if (event == null || event.eventId() == null || !"PAYMENT_REQUESTED".equals(event.eventType())
                || event.orderId() == null || event.userId() == null || event.occurredAt() == null
                || record.key() == null
                || !event.orderId().toString().equals(new String(record.key(), StandardCharsets.UTF_8))) {
            throw new InvalidEventException("Invalid payment request envelope or Kafka key");
        }

        Money amount;
        try {
            amount = new Money(event.amount());
        } catch (IllegalArgumentException exception) {
            throw new InvalidEventException("Invalid payment amount: " + exception.getMessage());
        }
        payments.pay(event.eventId(), event.orderId(), event.userId(), amount);
        acknowledgment.acknowledge();
    }

    private PaymentRequested read(byte[] payload) {
        if (payload == null) {
            throw new InvalidEventException("Missing payment request payload");
        }
        try {
            return json.readValue(payload, PaymentRequested.class);
        } catch (JacksonException exception) {
            throw new InvalidEventException("Invalid payment request JSON: " + exception.getClass().getSimpleName());
        }
    }

    private record PaymentRequested(UUID eventId, String eventType, UUID orderId, UUID userId,
                                    BigDecimal amount, Instant occurredAt) {
    }

}
