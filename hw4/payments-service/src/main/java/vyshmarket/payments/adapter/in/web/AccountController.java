package vyshmarket.payments.adapter.in.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vyshmarket.payments.adapter.in.web.dto.AccountResponse;
import vyshmarket.payments.adapter.in.web.dto.DepositRequest;
import vyshmarket.payments.application.port.in.Accounts;
import vyshmarket.payments.domain.model.Money;

import java.util.UUID;

@RestController
@RequestMapping("/users/{userId}/accounts")
@RequiredArgsConstructor
class AccountController {

    private final Accounts accounts;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AccountResponse create(@PathVariable UUID userId) {
        return AccountResponse.from(accounts.create(userId));
    }

    @PostMapping("/{accountId}/deposits")
    AccountResponse deposit(@PathVariable UUID userId, @PathVariable UUID accountId,
                            @RequestHeader(name = "Idempotency-Key", required = false) UUID idempotencyKey,
                            @Valid @RequestBody DepositRequest request) {
        return AccountResponse.from(accounts.deposit(userId, accountId, new Money(request.amount()), idempotencyKey));
    }

    @GetMapping("/{accountId}")
    AccountResponse balance(@PathVariable UUID userId, @PathVariable UUID accountId) {
        return AccountResponse.from(accounts.get(userId, accountId));
    }

}
