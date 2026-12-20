package vyshmarket.payments.application.port.out;

import vyshmarket.payments.domain.model.Money;

import java.util.UUID;

public interface DepositRequests {

    boolean claim(UUID userId, UUID key, UUID accountId, Money amount);

    Receipt get(UUID userId, UUID key);

    void complete(UUID userId, UUID key, Money balance);

    record Receipt(UUID accountId, Money amount, Money balance) {
    }

}
