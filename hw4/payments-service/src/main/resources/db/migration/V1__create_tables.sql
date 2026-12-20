CREATE TABLE accounts (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    balance NUMERIC(19,2) NOT NULL CHECK (balance >= 0),
    version BIGINT NOT NULL,
    CONSTRAINT accounts_user_id_key UNIQUE (user_id)
);

CREATE TABLE payments (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL,
    user_id UUID NOT NULL,
    account_id UUID REFERENCES accounts (id),
    amount NUMERIC(19,2) NOT NULL CHECK (amount >= 0),
    status VARCHAR(16) NOT NULL CHECK (status IN ('PAID', 'FAILED')),
    failure_reason VARCHAR(32),
    CONSTRAINT payments_order_id_key UNIQUE (order_id),
    CONSTRAINT payments_result_check CHECK (
        (status = 'PAID' AND account_id IS NOT NULL AND failure_reason IS NULL)
        OR (status = 'FAILED' AND failure_reason IS NOT NULL AND (
            (failure_reason = 'ACCOUNT_NOT_FOUND' AND account_id IS NULL)
            OR (failure_reason = 'INSUFFICIENT_FUNDS' AND account_id IS NOT NULL)
        ))
    )
);

CREATE TABLE inbox (
    event_id UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT current_timestamp
);

CREATE TABLE outbox (
    id UUID PRIMARY KEY,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(32) NOT NULL,
    topic VARCHAR(100) NOT NULL,
    payload JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ
);

CREATE INDEX outbox_pending_idx ON outbox (created_at, id) WHERE published_at IS NULL;
