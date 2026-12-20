package vyshmarket.payments.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class MoneyTest {

    @Test
    void normalizesScaleAndPreservesEquality() {
        var whole = new Money(new BigDecimal("100"));
        var fractional = new Money(new BigDecimal("100.000"));
        assertThat(whole).isEqualTo(fractional).hasSameHashCodeAs(fractional);
        assertThat(whole.amount()).isEqualTo(new BigDecimal("100.00"));
        assertThat(new Money(BigDecimal.ZERO).amount()).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void rejectsNull() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Money(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "100.123", "100000000000000000", "1e-1000000000", "1e1000000000"})
    void rejectsAmountsOutsideTheMoneyRange(String amount) {
        assertThatIllegalArgumentException().isThrownBy(() -> new Money(new BigDecimal(amount)));
    }

}
