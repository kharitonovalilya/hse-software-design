package vyshmarket.payments.adapter.in.web.dto;

import vyshmarket.payments.domain.model.Account;

import java.math.BigDecimal;
import java.util.UUID;

public record AccountResponse(UUID accountId, BigDecimal balance) {

    public static AccountResponse from(Account account) {
        return new AccountResponse(account.getId(), account.getBalance().amount());
    }

}
