package vyshmarket.payments.application.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vyshmarket.payments.application.port.in.PublishOutbox;
import vyshmarket.payments.application.port.out.MessagePublisher;
import vyshmarket.payments.application.port.out.Outbox;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
class OutboxPublisher implements PublishOutbox {

    private final Outbox outbox;
    private final MessagePublisher publisher;

    @Override
    @Transactional
    public boolean publishNext() {
        var next = outbox.lockNext();
        if (next.isEmpty()) {
            return false;
        }
        Outbox.Message message = next.get();
        publisher.send(message);
        outbox.markPublished(message.id(), Instant.now());
        log.debug("Kafka acknowledged outbox event {} for order {}", message.id(), message.orderId());
        return true;
    }

}
