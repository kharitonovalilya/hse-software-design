package vyshmarket.orders.adapter.in.web.dto;

import vyshmarket.orders.domain.model.Order;
import vyshmarket.orders.domain.model.OrderStatus;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderResponse(UUID orderId, BigDecimal amount, String description, OrderStatus status) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(order.getId(), order.getPrice().amount(), order.getDescription(), order.getStatus());
    }

}
