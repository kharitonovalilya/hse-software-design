package vyshmarket.payments.application.port.in;

import vyshmarket.payments.domain.model.Account;
import vyshmarket.payments.domain.model.Money;

import java.util.UUID;

public interface Accounts {

    Account create(UUID userId);

    Account get(UUID userId, UUID accountId);

    Account deposit(UUID userId, UUID accountId, Money amount, UUID idempotencyKey);

}
