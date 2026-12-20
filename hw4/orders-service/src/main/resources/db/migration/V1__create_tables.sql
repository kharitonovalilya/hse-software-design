CREATE TABLE orders (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    amount NUMERIC(19,2) NOT NULL CHECK (amount >= 0),
    description VARCHAR(500) NOT NULL CHECK (length(trim(description)) > 0),
    status VARCHAR(16) NOT NULL CHECK (status IN ('NEW', 'FINISHED', 'CANCELLED')),
    version BIGINT NOT NULL
);

CREATE INDEX orders_user_idx ON orders (user_id, id);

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
