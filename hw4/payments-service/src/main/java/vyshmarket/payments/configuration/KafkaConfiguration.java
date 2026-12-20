package vyshmarket.payments.configuration;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;
import vyshmarket.payments.application.exception.InvalidEventException;

import java.time.Duration;

import static vyshmarket.payments.configuration.KafkaTopics.DEAD_LETTER_SUFFIX;
import static vyshmarket.payments.configuration.KafkaTopics.PAYMENT_REQUESTS;
import static vyshmarket.payments.configuration.KafkaTopics.PAYMENT_RESULTS;

@Configuration
@Slf4j
class KafkaConfiguration {

    @Bean
    KafkaAdmin.NewTopics marketTopics() {
        return new KafkaAdmin.NewTopics(
                TopicBuilder.name(PAYMENT_REQUESTS).partitions(3).replicas(1).build(),
                TopicBuilder.name(PAYMENT_RESULTS).partitions(3).replicas(1).build(),
                TopicBuilder.name(PAYMENT_REQUESTS + DEAD_LETTER_SUFFIX).partitions(3).replicas(1).build(),
                TopicBuilder.name(PAYMENT_RESULTS + DEAD_LETTER_SUFFIX).partitions(3).replicas(1).build()
        );
    }

    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<byte[], byte[]> kafka,
                                           @Value("${market.kafka.retry-delay}") Duration retryDelay) {
        var recoverer = new DeadLetterPublishingRecoverer(kafka, (record, exception) -> {
            String destination = record.topic() + DEAD_LETTER_SUFFIX;
            log.error("Routing {}-{}@{} to {}: {}", record.topic(), record.partition(), record.offset(),
                    destination, exception.getCause() == null ? exception.toString() : exception.getCause().toString());
            return new TopicPartition(destination, record.partition());
        });
        recoverer.setFailIfSendResultIsError(true);
        recoverer.setWaitForSendResultTimeout(Duration.ofSeconds(6));

        var handler = new DefaultErrorHandler(recoverer,
                new FixedBackOff(retryDelay.toMillis(), FixedBackOff.UNLIMITED_ATTEMPTS));
        handler.addNotRetryableExceptions(InvalidEventException.class, DataIntegrityViolationException.class);
        handler.setCommitRecovered(true);
        handler.setAckAfterHandle(false);
        handler.setRetryListeners((record, exception, attempt) -> {
            if (attempt == 1 || attempt % 10 == 0) {
                log.warn("Kafka record {}-{}@{} failed on attempt {}: {}", record.topic(), record.partition(),
                        record.offset(), attempt, exception.getCause() == null ? exception.toString() : exception.getCause().toString());
            }
        });
        return handler;
    }

}
