package vyshmarket.payments.adapter.in.scheduler;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vyshmarket.payments.application.port.in.PublishOutbox;

@Component
@ConditionalOnProperty(name = "market.outbox.enabled", havingValue = "true", matchIfMissing = true)
@Slf4j
class OutboxScheduler {

    private final PublishOutbox publisher;
    private final int batchSize;

    OutboxScheduler(PublishOutbox publisher, @Value("${market.outbox.batch-size}") int batchSize) {
        this.publisher = publisher;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${market.outbox.poll-interval}")
    void publishPending() {
        try {
            for (int published = 0; published < batchSize; published++) {
                if (!publisher.publishNext()) {
                    return;
                }
            }
        } catch (RuntimeException exception) {
            log.warn("Outbox publication will be retried: {}", exception.toString());
        }
    }

}
