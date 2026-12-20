package vyshmarket.orders.adapter.in.web.dto;

import vyshmarket.orders.domain.model.Order;
import vyshmarket.orders.domain.model.OrderStatus;

import java.util.UUID;

public record OrderStatusResponse(UUID orderId, OrderStatus status) {

    public static OrderStatusResponse from(Order order) {
        return new OrderStatusResponse(order.getId(), order.getStatus());
    }

}
