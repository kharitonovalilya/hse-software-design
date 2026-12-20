package vyshmarket.orders.domain.model;

import lombok.Getter;
import vyshmarket.orders.domain.exception.InvalidOrderTransitionException;

import java.util.Objects;
import java.util.UUID;

@Getter
public class Order {

    private final UUID id;
    private final UUID userId;
    private final Price price;
    private final String description;
    private OrderStatus status;

    private Order(UUID id, UUID userId, Price price, String description, OrderStatus status) {
        this.id = Objects.requireNonNull(id, "id");
        this.userId = Objects.requireNonNull(userId, "userId");
        this.price = Objects.requireNonNull(price, "price");
        if (description == null || description.isBlank() || description.length() > 500 || description.indexOf(0) >= 0) {
            throw new IllegalArgumentException("Description must be non-blank, at most 500 characters and contain no NUL");
        }
        this.description = description;
        this.status = Objects.requireNonNull(status, "status");
    }

    public static Order create(UUID userId, Price price, String description) {
        return new Order(UUID.randomUUID(), userId, price, description, OrderStatus.NEW);
    }

    public static Order restore(UUID id, UUID userId, Price price, String description, OrderStatus status) {
        return new Order(id, userId, price, description, status);
    }

    public void complete() {
        transitionTo(OrderStatus.FINISHED);
    }

    public void cancel() {
        transitionTo(OrderStatus.CANCELLED);
    }

    private void transitionTo(OrderStatus target) {
        if (status != OrderStatus.NEW && status != target) {
            throw new InvalidOrderTransitionException("Order %s cannot transition from %s to %s"
                    .formatted(id, status, target));
        }
        status = target;
    }

}
