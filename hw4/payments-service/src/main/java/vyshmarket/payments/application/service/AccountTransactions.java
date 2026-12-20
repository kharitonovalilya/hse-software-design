package vyshmarket.payments.application.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vyshmarket.payments.application.exception.IdempotencyConflictException;
import vyshmarket.payments.application.exception.ResourceNotFoundException;
import vyshmarket.payments.application.port.out.AccountRepository;
import vyshmarket.payments.application.port.out.DepositRequests;
import vyshmarket.payments.domain.model.Account;
import vyshmarket.payments.domain.model.Money;

import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
class AccountTransactions {

    private final AccountRepository accounts;
    private final DepositRequests deposits;

    @Transactional
    public Account deposit(UUID userId, UUID accountId, Money amount, UUID idempotencyKey) {
        if (idempotencyKey != null && !deposits.claim(userId, idempotencyKey, accountId, amount)) {
            DepositRequests.Receipt receipt = deposits.get(userId, idempotencyKey);
            if (!receipt.accountId().equals(accountId) || !receipt.amount().equals(amount)) {
                throw new IdempotencyConflictException();
            }
            return Account.restore(accountId, userId, receipt.balance());
        }

        Account account = findOwnedAccount(userId, accountId);
        account.deposit(amount);
        accounts.updateBalance(account);
        if (idempotencyKey != null) {
            deposits.complete(userId, idempotencyKey, account.getBalance());
        }
        log.info("Deposited {} to account {}", amount.amount(), accountId);
        return account;
    }

    Account findOwnedAccount(UUID userId, UUID accountId) {
        return accounts.findById(accountId)
                .filter(account -> account.getUserId().equals(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
    }

}
