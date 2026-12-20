package vyshmarket.payments.application.port.in;

import vyshmarket.payments.domain.model.Money;

import java.util.UUID;

public interface PayOrder {

    void pay(UUID eventId, UUID orderId, UUID userId, Money amount);

}
