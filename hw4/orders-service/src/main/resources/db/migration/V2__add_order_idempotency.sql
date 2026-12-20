ALTER TABLE orders
    ADD COLUMN idempotency_key UUID,
    ADD CONSTRAINT orders_user_idempotency_key UNIQUE (user_id, idempotency_key);
