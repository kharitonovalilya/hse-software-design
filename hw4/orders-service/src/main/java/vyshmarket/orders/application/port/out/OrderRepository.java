package vyshmarket.orders.application.port.out;

import vyshmarket.orders.domain.model.Order;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository {

    boolean insert(Order order, UUID idempotencyKey);

    Optional<Order> findByIdempotencyKey(UUID userId, UUID idempotencyKey);

    Optional<Order> findById(UUID orderId);

    List<Order> findByUserId(UUID userId);

    void updateStatus(Order order);

}
