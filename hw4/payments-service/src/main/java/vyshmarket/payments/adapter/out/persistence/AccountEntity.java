package vyshmarket.payments.adapter.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import vyshmarket.payments.domain.model.Account;
import vyshmarket.payments.domain.model.Money;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "accounts")
class AccountEntity {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, unique = true)
    private UUID userId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Version
    private long version;

    protected AccountEntity() {
    }

    Account toDomain() {
        return Account.restore(id, userId, new Money(balance));
    }

    void updateBalance(Account account) {
        balance = account.getBalance().amount();
    }

}
