CREATE TABLE order_idempotency (
    idempotency_key VARCHAR(64) PRIMARY KEY,
    isbn            VARCHAR(13) NOT NULL,
    quantity        INTEGER NOT NULL CHECK (quantity BETWEEN 1 AND 5),
    state           VARCHAR(16) NOT NULL CHECK (state IN ('IN_PROGRESS', 'COMPLETED')),
    order_id        BIGINT UNIQUE REFERENCES orders(id),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT order_idempotency_result_check CHECK (
        (state = 'IN_PROGRESS' AND order_id IS NULL)
        OR (state = 'COMPLETED' AND order_id IS NOT NULL)
    )
);