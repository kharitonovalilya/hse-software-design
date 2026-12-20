package vyshmarket.payments.domain.model;

import lombok.Getter;
import vyshmarket.payments.domain.exception.InsufficientFundsException;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

@Getter
public class Account {

    private final UUID id;
    private final UUID userId;
    private Money balance;

    private Account(UUID id, UUID userId, Money balance) {
        this.id = Objects.requireNonNull(id, "id");
        this.userId = Objects.requireNonNull(userId, "userId");
        this.balance = Objects.requireNonNull(balance, "balance");
    }

    public static Account create(UUID userId) {
        return new Account(UUID.randomUUID(), userId, new Money(BigDecimal.ZERO));
    }

    public static Account restore(UUID id, UUID userId, Money balance) {
        return new Account(id, userId, balance);
    }

    public void deposit(Money amount) {
        if (amount.amount().signum() == 0) {
            throw new IllegalArgumentException("Deposit must be positive");
        }
        balance = new Money(balance.amount().add(amount.amount()));
    }

    public void withdraw(Money amount) {
        if (balance.amount().compareTo(amount.amount()) < 0) {
            throw new InsufficientFundsException();
        }
        balance = new Money(balance.amount().subtract(amount.amount()));
    }

}
