package vyshmarket.orders.application.port.in;

import java.util.UUID;

public interface ApplyPaymentResult {

    void apply(UUID eventId, UUID orderId, UUID userId, boolean paid);

}
