package vyshmarket.payments.application.port.out;

import vyshmarket.payments.domain.model.Payment;

public interface PaymentResults {

    void enqueue(Payment payment);

}
