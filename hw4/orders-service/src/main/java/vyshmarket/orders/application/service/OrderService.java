package vyshmarket.orders.application.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vyshmarket.orders.application.exception.IdempotencyConflictException;
import vyshmarket.orders.application.exception.InvalidEventException;
import vyshmarket.orders.application.exception.ResourceNotFoundException;
import vyshmarket.orders.application.port.in.ApplyPaymentResult;
import vyshmarket.orders.application.port.in.Orders;
import vyshmarket.orders.application.port.out.Inbox;
import vyshmarket.orders.application.port.out.OrderRepository;
import vyshmarket.orders.application.port.out.PaymentRequests;
import vyshmarket.orders.domain.exception.InvalidOrderTransitionException;
import vyshmarket.orders.domain.model.Order;
import vyshmarket.orders.domain.model.OrderStatus;
import vyshmarket.orders.domain.model.Price;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService implements Orders, ApplyPaymentResult {

    private final OrderRepository orders;
    private final PaymentRequests requests;
    private final Inbox inbox;

    @Override
    @Transactional
    public Order create(UUID userId, Price price, String description, UUID idempotencyKey) {
        Order order = Order.create(userId, price, description);
        if (!orders.insert(order, idempotencyKey)) {
            Order existing = orders.findByIdempotencyKey(userId, idempotencyKey).orElseThrow();
            if (!existing.getPrice().equals(price) || !existing.getDescription().equals(description)) {
                throw new IdempotencyConflictException();
            }
            return existing;
        }
        requests.enqueue(order);
        log.info("Created order {} for user {}", order.getId(), userId);
        return order;
    }

    @Override
    @Transactional(readOnly = true)
    public Order get(UUID userId, UUID orderId) {
        return orders.findById(orderId)
                .filter(order -> order.getUserId().equals(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Order> list(UUID userId) {
        return orders.findByUserId(userId);
    }

    @Override
    @Transactional
    public void apply(UUID eventId, UUID orderId, UUID userId, boolean paid) {
        if (!inbox.register(eventId)) {
            log.debug("Payment result {} for order {} was already processed", eventId, orderId);
            return;
        }

        Order order = orders.findById(orderId)
                .filter(found -> found.getUserId().equals(userId))
                .orElseThrow(() -> new InvalidEventException("Result refers to an unknown order or owner: " + orderId));
        OrderStatus originalStatus = order.getStatus();
        try {
            if (paid) {
                order.complete();
            } else {
                order.cancel();
            }
        } catch (InvalidOrderTransitionException exception) {
            throw new InvalidEventException(exception.getMessage());
        }

        if (originalStatus != order.getStatus()) {
            orders.updateStatus(order);
            log.info("Processed payment result {} for order {}: {}", eventId, orderId, order.getStatus());
        }
    }

}
