package vyshmarket.payments.domain.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class PaymentTest {

    private final UUID order = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();
    private final Account account = Account.create(user);
    private final Money amount = new Money(BigDecimal.TEN);

    @Test
    void constructsFinalResults() {
        Payment paid = Payment.paid(order, account, amount);
        assertThat(paid.status()).isEqualTo(PaymentStatus.PAID);
        assertThat(paid.accountId()).isEqualTo(account.getId());
        assertThat(paid.failureReason()).isNull();

        Payment noAccount = Payment.failed(order, user, null, amount, PaymentFailureReason.ACCOUNT_NOT_FOUND);
        assertThat(noAccount.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(noAccount.accountId()).isNull();
        assertThat(noAccount.failureReason()).isEqualTo(PaymentFailureReason.ACCOUNT_NOT_FOUND);
    }

    @Test
    void rejectsInconsistentAccountAndReason() {
        assertThatIllegalArgumentException().isThrownBy(() -> Payment.failed(order, user, null, amount,
                PaymentFailureReason.INSUFFICIENT_FUNDS));
        assertThatIllegalArgumentException().isThrownBy(() -> Payment.failed(order, user, account.getId(), amount,
                PaymentFailureReason.ACCOUNT_NOT_FOUND));
        assertThatIllegalArgumentException().isThrownBy(() ->
                new Payment(UUID.randomUUID(), order, user, null, amount, PaymentStatus.PAID, null));
        assertThatIllegalArgumentException().isThrownBy(() ->
                Payment.failed(order, user, account.getId(), amount, null));
    }

}
