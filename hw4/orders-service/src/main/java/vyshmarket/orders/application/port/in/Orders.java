package vyshmarket.orders.application.port.in;

import vyshmarket.orders.domain.model.Order;
import vyshmarket.orders.domain.model.Price;

import java.util.List;
import java.util.UUID;

public interface Orders {

    Order create(UUID userId, Price price, String description, UUID idempotencyKey);

    Order get(UUID userId, UUID orderId);

    List<Order> list(UUID userId);

}
