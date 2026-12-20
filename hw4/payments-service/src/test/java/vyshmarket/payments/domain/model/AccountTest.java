package vyshmarket.payments.domain.model;

import org.junit.jupiter.api.Test;
import vyshmarket.payments.domain.exception.InsufficientFundsException;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountTest {

    private final Account account = Account.create(UUID.randomUUID());

    @Test
    void startsAtZeroAndAcceptsOnlyPositiveDeposits() {
        assertThat(account.getBalance()).isEqualTo(money("0"));
        assertThatIllegalArgumentException().isThrownBy(() -> account.deposit(money("0")));
        assertThatIllegalArgumentException().isThrownBy(() -> account.deposit(money("-1")));
        account.deposit(money("7.50"));
        assertThat(account.getBalance()).isEqualTo(money("7.50"));
    }

    @Test
    void withdrawsZeroPartOrAllWithoutAllowingAnOverdraft() {
        account.withdraw(money("0"));
        account.deposit(money("7.50"));
        account.withdraw(money("2.50"));
        assertThat(account.getBalance()).isEqualTo(money("5"));
        assertThatThrownBy(() -> account.withdraw(money("5.01"))).isInstanceOf(InsufficientFundsException.class);
        assertThat(account.getBalance()).isEqualTo(money("5"));
        account.withdraw(money("5"));
        assertThat(account.getBalance()).isEqualTo(money("0"));
    }

    @Test
    void rejectsBalanceOverflow() {
        Money maximum = money("99999999999999999.99");
        account.deposit(maximum);
        assertThatIllegalArgumentException().isThrownBy(() -> account.deposit(money("0.01")));
        assertThat(account.getBalance()).isEqualTo(maximum);
    }

    private static Money money(String amount) {
        return new Money(new BigDecimal(amount));
    }

}
