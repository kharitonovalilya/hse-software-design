package vyshmarket.payments.application.port.out;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface Outbox {

    void append(UUID id, UUID orderId, String eventType, String topic, String payload, Instant createdAt);

    Optional<Message> lockNext();

    void markPublished(UUID eventId, Instant publishedAt);

    record Message(UUID id, UUID orderId, String topic, String payload) {
    }

}
