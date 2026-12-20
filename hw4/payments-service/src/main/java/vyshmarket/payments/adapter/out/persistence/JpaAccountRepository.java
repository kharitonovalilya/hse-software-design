package vyshmarket.payments.adapter.out.persistence;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vyshmarket.payments.application.port.out.AccountRepository;
import vyshmarket.payments.domain.model.Account;

import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
class JpaAccountRepository implements AccountRepository {

    private final EntityManager entityManager;
    private final JdbcClient jdbc;

    @Override
    public boolean insert(Account account) {
        return jdbc.sql("""
                INSERT INTO accounts (id, user_id, balance, version)
                VALUES (?, ?, ?, 0) ON CONFLICT (user_id) DO NOTHING
                """)
                .params(account.getId(), account.getUserId(), account.getBalance().amount())
                .update() == 1;
    }

    @Override
    public Optional<Account> findById(UUID accountId) {
        return Optional.ofNullable(entityManager.find(AccountEntity.class, accountId)).map(AccountEntity::toDomain);
    }

    @Override
    public Optional<Account> findByUserId(UUID userId) {
        AccountEntity entity = entityManager.createQuery("FROM AccountEntity WHERE userId = :userId", AccountEntity.class)
                .setParameter("userId", userId)
                .getSingleResultOrNull();
        return Optional.ofNullable(entity).map(AccountEntity::toDomain);
    }

    @Override
    public void updateBalance(Account account) {
        // Use the managed entity loaded by findById or findByUserId in this transaction.
        entityManager.find(AccountEntity.class, account.getId()).updateBalance(account);
    }

}
