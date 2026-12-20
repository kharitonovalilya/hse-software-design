package vyshmarket.orders.adapter.out.persistence;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vyshmarket.orders.application.port.out.OrderRepository;
import vyshmarket.orders.domain.model.Order;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
class JpaOrderRepository implements OrderRepository {

    private final EntityManager entityManager;
    private final JdbcClient jdbc;

    @Override
    public boolean insert(Order order, UUID idempotencyKey) {
        return jdbc.sql("""
                INSERT INTO orders (id, user_id, amount, description, status, version, idempotency_key)
                VALUES (?, ?, ?, ?, ?, 0, ?)
                ON CONFLICT (user_id, idempotency_key) DO NOTHING
                """)
                .params(order.getId(), order.getUserId(), order.getPrice().amount(), order.getDescription(),
                        order.getStatus().name(), idempotencyKey)
                .update() == 1;
    }

    @Override
    public Optional<Order> findByIdempotencyKey(UUID userId, UUID idempotencyKey) {
        OrderEntity entity = entityManager.createQuery(
                        "FROM OrderEntity WHERE userId = :userId AND idempotencyKey = :key", OrderEntity.class)
                .setParameter("userId", userId)
                .setParameter("key", idempotencyKey)
                .getSingleResultOrNull();
        return Optional.ofNullable(entity).map(OrderEntity::toDomain);
    }

    @Override
    public Optional<Order> findById(UUID orderId) {
        return Optional.ofNullable(entityManager.find(OrderEntity.class, orderId)).map(OrderEntity::toDomain);
    }

    @Override
    public List<Order> findByUserId(UUID userId) {
        return entityManager.createQuery("FROM OrderEntity WHERE userId = :userId ORDER BY id", OrderEntity.class)
                .setParameter("userId", userId)
                .getResultList().stream().map(OrderEntity::toDomain).toList();
    }

    @Override
    public void updateStatus(Order order) {
        // find returns the entity read earlier in this transaction, with its original version.
        entityManager.find(OrderEntity.class, order.getId()).updateStatus(order);
    }

}
