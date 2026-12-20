package vyshmarket.payments.application.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vyshmarket.payments.application.exception.ConcurrentPaymentException;
import vyshmarket.payments.application.exception.InvalidEventException;
import vyshmarket.payments.application.port.in.PayOrder;
import vyshmarket.payments.application.port.out.AccountRepository;
import vyshmarket.payments.application.port.out.Inbox;
import vyshmarket.payments.application.port.out.PaymentRepository;
import vyshmarket.payments.application.port.out.PaymentResults;
import vyshmarket.payments.domain.exception.InsufficientFundsException;
import vyshmarket.payments.domain.model.Account;
import vyshmarket.payments.domain.model.Money;
import vyshmarket.payments.domain.model.Payment;
import vyshmarket.payments.domain.model.PaymentFailureReason;

import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService implements PayOrder {

    private final Inbox inbox;
    private final AccountRepository accounts;
    private final PaymentRepository payments;
    private final PaymentResults results;

    @Override
    @Transactional
    public void pay(UUID eventId, UUID orderId, UUID userId, Money amount) {
        if (!inbox.register(eventId)) {
            log.debug("Payment request {} for order {} was already processed", eventId, orderId);
            return;
        }

        Optional<Payment> existing = payments.findByOrderId(orderId);
        if (existing.isPresent()) {
            Payment payment = existing.get();
            if (!payment.userId().equals(userId) || !payment.amount().equals(amount)) {
                throw new InvalidEventException("Request contradicts the saved payment for order " + orderId);
            }
            log.debug("Payment {} already exists for order {}", payment.id(), orderId);
            return;
        }

        Payment payment = charge(orderId, userId, amount);
        if (!payments.insert(payment)) {
            throw new ConcurrentPaymentException("Concurrent payment for order " + orderId);
        }
        results.enqueue(payment);
        log.info("Processed event {} for order {}, payment {}: {} {}",
                eventId, orderId, payment.id(), payment.status(), payment.failureReason());
    }

    private Payment charge(UUID orderId, UUID userId, Money amount) {
        Optional<Account> found = accounts.findByUserId(userId);
        if (found.isEmpty()) {
            return Payment.failed(orderId, userId, null, amount, PaymentFailureReason.ACCOUNT_NOT_FOUND);
        }

        Account account = found.get();
        try {
            account.withdraw(amount);
        } catch (InsufficientFundsException exception) {
            return Payment.failed(orderId, userId, account.getId(), amount, PaymentFailureReason.INSUFFICIENT_FUNDS);
        }
        accounts.updateBalance(account);
        return Payment.paid(orderId, account, amount);
    }

}
