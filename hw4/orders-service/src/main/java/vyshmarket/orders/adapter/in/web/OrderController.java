package vyshmarket.orders.adapter.in.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vyshmarket.orders.adapter.in.web.dto.CreateOrderRequest;
import vyshmarket.orders.adapter.in.web.dto.OrderResponse;
import vyshmarket.orders.adapter.in.web.dto.OrderStatusResponse;
import vyshmarket.orders.application.port.in.Orders;
import vyshmarket.orders.domain.model.OrderStatus;
import vyshmarket.orders.domain.model.Price;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/users/{userId}/orders")
@RequiredArgsConstructor
class OrderController {

    private final Orders orders;

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    OrderStatusResponse create(@PathVariable UUID userId,
                               @RequestHeader(name = "Idempotency-Key", required = false) UUID idempotencyKey,
                               @Valid @RequestBody CreateOrderRequest request) {
        var order = orders.create(userId, new Price(request.amount()), request.description(), idempotencyKey);
        return new OrderStatusResponse(order.getId(), OrderStatus.NEW);
    }

    @GetMapping
    List<OrderResponse> list(@PathVariable UUID userId) {
        return orders.list(userId).stream().map(OrderResponse::from).toList();
    }

    @GetMapping("/{orderId}/status")
    OrderStatusResponse status(@PathVariable UUID userId, @PathVariable UUID orderId) {
        return OrderStatusResponse.from(orders.get(userId, orderId));
    }

}
