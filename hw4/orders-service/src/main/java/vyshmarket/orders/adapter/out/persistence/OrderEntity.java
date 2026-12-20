package vyshmarket.orders.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import vyshmarket.orders.domain.model.Order;
import vyshmarket.orders.domain.model.OrderStatus;
import vyshmarket.orders.domain.model.Price;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "orders")
class OrderEntity {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private OrderStatus status;

    @Column(name = "idempotency_key")
    private UUID idempotencyKey;

    @Version
    private long version;

    protected OrderEntity() {
    }

    Order toDomain() {
        return Order.restore(id, userId, new Price(amount), description, status);
    }

    void updateStatus(Order order) {
        status = order.getStatus();
    }

}
