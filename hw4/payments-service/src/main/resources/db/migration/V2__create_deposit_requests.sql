CREATE TABLE deposit_requests (
    user_id UUID NOT NULL,
    idempotency_key UUID NOT NULL,
    account_id UUID NOT NULL,
    amount NUMERIC(19,2) NOT NULL CHECK (amount >= 0),
    resulting_balance NUMERIC(19,2) CHECK (resulting_balance >= 0),
    PRIMARY KEY (user_id, idempotency_key)
);
