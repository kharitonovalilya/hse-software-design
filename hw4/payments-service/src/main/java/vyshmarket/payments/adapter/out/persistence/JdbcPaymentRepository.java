package vyshmarket.payments.adapter.out.persistence;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vyshmarket.payments.application.port.out.PaymentRepository;
import vyshmarket.payments.domain.model.Money;
import vyshmarket.payments.domain.model.Payment;
import vyshmarket.payments.domain.model.PaymentFailureReason;
import vyshmarket.payments.domain.model.PaymentStatus;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
class JdbcPaymentRepository implements PaymentRepository {

    private final JdbcClient jdbc;

    @Override
    public Optional<Payment> findByOrderId(UUID orderId) {
        return jdbc.sql("SELECT * FROM payments WHERE order_id = ?")
                .param(orderId)
                .query(this::toDomain)
                .optional();
    }

    @Override
    public boolean insert(Payment payment) {
        String reason = payment.failureReason() == null ? null : payment.failureReason().name();
        return jdbc.sql("""
                INSERT INTO payments (id, order_id, user_id, account_id, amount, status, failure_reason)
                VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT (order_id) DO NOTHING
                """)
                .params(payment.id(), payment.orderId(), payment.userId(), payment.accountId(),
                        payment.amount().amount(), payment.status().name(), reason)
                .update() == 1;
    }

    private Payment toDomain(ResultSet row, int rowNumber) throws SQLException {
        String reason = row.getString("failure_reason");
        return new Payment(row.getObject("id", UUID.class), row.getObject("order_id", UUID.class),
                row.getObject("user_id", UUID.class), row.getObject("account_id", UUID.class),
                new Money(row.getBigDecimal("amount")), PaymentStatus.valueOf(row.getString("status")),
                reason == null ? null : PaymentFailureReason.valueOf(reason));
    }

}
