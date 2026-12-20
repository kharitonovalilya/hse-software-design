package vyshmarket.payments.adapter.out.kafka;

import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import vyshmarket.payments.application.port.out.MessagePublisher;
import vyshmarket.payments.application.port.out.Outbox;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
@RequiredArgsConstructor
class KafkaMessagePublisher implements MessagePublisher {

    private final KafkaTemplate<byte[], byte[]> kafka;

    @Override
    public void send(Outbox.Message message) {
        try {
            kafka.send(message.topic(), message.orderId().toString().getBytes(StandardCharsets.UTF_8),
                            message.payload().getBytes(StandardCharsets.UTF_8))
                    .get(6, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Outbox publication interrupted: " + message.id(), exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new IllegalStateException("Kafka acknowledgement missing for event " + message.id(), exception);
        }
    }

}
