package vyshmarket.payments.adapter.out.kafka;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import vyshmarket.payments.application.port.out.Outbox;
import vyshmarket.payments.application.port.out.PaymentResults;
import vyshmarket.payments.configuration.KafkaTopics;
import vyshmarket.payments.domain.model.Payment;
import vyshmarket.payments.domain.model.PaymentFailureReason;
import vyshmarket.payments.domain.model.PaymentStatus;

import java.time.Instant;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class PaymentResultOutbox implements PaymentResults {

    private final Outbox outbox;
    private final JsonMapper json;

    @Override
    public void enqueue(Payment payment) {
        String type = payment.status() == PaymentStatus.PAID ? "ORDER_PAID" : "ORDER_PAYMENT_FAILED";
        var event = new PaymentResult(UUID.randomUUID(), type, payment.orderId(), payment.userId(), payment.id(),
                payment.failureReason(), Instant.now());
        outbox.append(event.eventId(), event.orderId(), type, KafkaTopics.PAYMENT_RESULTS,
                json.writeValueAsString(event), event.occurredAt());
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private record PaymentResult(UUID eventId, String eventType, UUID orderId, UUID userId, UUID paymentId,
                                 PaymentFailureReason reason, Instant occurredAt) {
    }

}
