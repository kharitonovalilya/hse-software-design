package vyshmarket.payments.adapter.out.persistence;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vyshmarket.payments.application.port.out.DepositRequests;
import vyshmarket.payments.domain.model.Money;

import java.util.UUID;

@Repository
@RequiredArgsConstructor
class JdbcDepositRequests implements DepositRequests {

    private final JdbcClient jdbc;

    @Override
    public boolean claim(UUID userId, UUID key, UUID accountId, Money amount) {
        return jdbc.sql("""
                INSERT INTO deposit_requests (user_id, idempotency_key, account_id, amount)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (user_id, idempotency_key) DO NOTHING
                """)
                .params(userId, key, accountId, amount.amount())
                .update() == 1;
    }

    @Override
    public Receipt get(UUID userId, UUID key) {
        return jdbc.sql("""
                SELECT account_id, amount, resulting_balance FROM deposit_requests
                WHERE user_id = ? AND idempotency_key = ?
                """)
                .params(userId, key)
                .query((row, number) -> new Receipt(row.getObject("account_id", UUID.class),
                        new Money(row.getBigDecimal("amount")), new Money(row.getBigDecimal("resulting_balance"))))
                .single();
    }

    @Override
    public void complete(UUID userId, UUID key, Money balance) {
        jdbc.sql("""
                UPDATE deposit_requests SET resulting_balance = ?
                WHERE user_id = ? AND idempotency_key = ?
                """)
                .params(balance.amount(), userId, key)
                .update();
    }

}
