package vyshmarket.payments.application.port.out;

import vyshmarket.payments.domain.model.Payment;

import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository {

    Optional<Payment> findByOrderId(UUID orderId);

    boolean insert(Payment payment);

}
