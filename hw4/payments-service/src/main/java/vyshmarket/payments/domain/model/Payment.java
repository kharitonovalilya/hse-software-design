package vyshmarket.payments.domain.model;

import java.util.Objects;
import java.util.UUID;

public record Payment(UUID id, UUID orderId, UUID userId, UUID accountId, Money amount,
                      PaymentStatus status, PaymentFailureReason failureReason) {

    public Payment {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(orderId, "orderId");
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(status, "status");
        if (status == PaymentStatus.PAID && (accountId == null || failureReason != null)
                || status == PaymentStatus.FAILED && (failureReason == null
                || (accountId == null) != (failureReason == PaymentFailureReason.ACCOUNT_NOT_FOUND))) {
            throw new IllegalArgumentException("Account and failure reason must match the payment status");
        }
    }

    public static Payment paid(UUID orderId, Account account, Money amount) {
        return new Payment(UUID.randomUUID(), orderId, account.getUserId(), account.getId(), amount,
                PaymentStatus.PAID, null);
    }

    public static Payment failed(UUID orderId, UUID userId, UUID accountId, Money amount,
                                 PaymentFailureReason reason) {
        return new Payment(UUID.randomUUID(), orderId, userId, accountId, amount, PaymentStatus.FAILED, reason);
    }

}
