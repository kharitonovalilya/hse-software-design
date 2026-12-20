package vyshmarket.payments.adapter.out.persistence;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vyshmarket.payments.application.port.out.Inbox;
import vyshmarket.payments.application.port.out.Outbox;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
class MessageStore implements Inbox, Outbox {

    private final JdbcClient jdbc;

    @Override
    public boolean register(UUID eventId) {
        return jdbc.sql("INSERT INTO inbox (event_id) VALUES (?) ON CONFLICT (event_id) DO NOTHING")
                .param(eventId)
                .update() == 1;
    }

    @Override
    public void append(UUID id, UUID orderId, String eventType, String topic, String payload, Instant createdAt) {
        jdbc.sql("""
                INSERT INTO outbox (id, aggregate_id, event_type, topic, payload, created_at)
                VALUES (?, ?, ?, ?, CAST(? AS jsonb), ?)
                """)
                .params(id, orderId, eventType, topic, payload, createdAt.atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public Optional<Message> lockNext() {
        return jdbc.sql("""
                SELECT id, aggregate_id, topic, payload FROM outbox
                WHERE published_at IS NULL
                ORDER BY created_at, id
                LIMIT 1 FOR UPDATE SKIP LOCKED
                """)
                .query((row, number) -> new Message(row.getObject("id", UUID.class),
                        row.getObject("aggregate_id", UUID.class), row.getString("topic"), row.getString("payload")))
                .optional();
    }

    @Override
    public void markPublished(UUID eventId, Instant publishedAt) {
        jdbc.sql("UPDATE outbox SET published_at = ? WHERE id = ?")
                .params(publishedAt.atOffset(ZoneOffset.UTC), eventId)
                .update();
    }

}
