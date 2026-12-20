package vyshmarket.orders.adapter.out.kafka;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import vyshmarket.orders.application.port.out.Outbox;
import vyshmarket.orders.application.port.out.PaymentRequests;
import vyshmarket.orders.configuration.KafkaTopics;
import vyshmarket.orders.domain.model.Order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class PaymentRequestOutbox implements PaymentRequests {

    private static final String TYPE = "PAYMENT_REQUESTED";

    private final Outbox outbox;
    private final JsonMapper json;

    @Override
    public void enqueue(Order order) {
        var event = new PaymentRequested(UUID.randomUUID(), TYPE, order.getId(), order.getUserId(),
                order.getPrice().amount(), Instant.now());
        outbox.append(event.eventId(), event.orderId(), TYPE, KafkaTopics.PAYMENT_REQUESTS,
                json.writeValueAsString(event), event.occurredAt());
    }

    private record PaymentRequested(UUID eventId, String eventType, UUID orderId, UUID userId,
                                    BigDecimal amount, Instant occurredAt) {
    }

}
