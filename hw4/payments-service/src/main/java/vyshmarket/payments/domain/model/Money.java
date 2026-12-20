package vyshmarket.payments.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record Money(BigDecimal amount) {

    private static final int MAX_INTEGER_DIGITS = 17;
    private static final int AMOUNT_SCALE = 2;

    public Money {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException("Amount must be non-negative");
        }
        if (amount.signum() == 0) {
            amount = BigDecimal.ZERO.setScale(2);
        } else {
            if ((long) amount.precision() - amount.scale() > MAX_INTEGER_DIGITS || amount.stripTrailingZeros().scale() > AMOUNT_SCALE) {
                throw new IllegalArgumentException("Amount must fit NUMERIC(19,2) without rounding");
            }
            amount = amount.setScale(2, RoundingMode.UNNECESSARY);
        }
    }

}
