package vyshmarket.payments.application.port.out;

import vyshmarket.payments.domain.model.Account;

import java.util.Optional;
import java.util.UUID;

public interface AccountRepository {

    boolean insert(Account account);

    Optional<Account> findById(UUID accountId);

    Optional<Account> findByUserId(UUID userId);

    void updateBalance(Account account);

}
