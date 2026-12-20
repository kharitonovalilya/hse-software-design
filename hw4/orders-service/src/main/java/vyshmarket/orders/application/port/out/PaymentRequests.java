package vyshmarket.orders.application.port.out;

import vyshmarket.orders.domain.model.Order;

public interface PaymentRequests {

    void enqueue(Order order);

}
