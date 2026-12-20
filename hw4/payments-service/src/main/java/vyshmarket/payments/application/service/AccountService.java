package vyshmarket.payments.application.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vyshmarket.payments.application.exception.AccountAlreadyExistsException;
import vyshmarket.payments.application.port.in.Accounts;
import vyshmarket.payments.application.port.out.AccountRepository;
import vyshmarket.payments.domain.model.Account;
import vyshmarket.payments.domain.model.Money;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AccountService implements Accounts {

    private static final int DEPOSIT_ATTEMPTS = 4;

    private final AccountRepository accounts;
    private final AccountTransactions transactions;

    @Override
    @Transactional
    public Account create(UUID userId) {
        Account account = Account.create(userId);
        if (!accounts.insert(account)) {
            throw new AccountAlreadyExistsException("User already has an account");
        }
        log.info("Created account {} for user {}", account.getId(), userId);
        return account;
    }

    @Override
    @Transactional(readOnly = true)
    public Account get(UUID userId, UUID accountId) {
        return transactions.findOwnedAccount(userId, accountId);
    }

    @Override
    @Transactional(propagation = Propagation.NEVER)
    public Account deposit(UUID userId, UUID accountId, Money amount, UUID idempotencyKey) {
        for (int attempt = 1; ; attempt++) {
            try {
                return transactions.deposit(userId, accountId, amount, idempotencyKey);
            } catch (OptimisticLockingFailureException exception) {
                log.warn("Concurrent update of account {} during deposit, attempt {}", accountId, attempt);
                if (attempt == DEPOSIT_ATTEMPTS) {
                    throw exception;
                }
            }
        }
    }

}
