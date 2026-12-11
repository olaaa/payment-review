CREATE TABLE payments (
    -- uuidv7() есть в PostgreSQL 18: значения растут со временем,
    -- вставки идут в конец индекса, а не в случайные страницы
    id              UUID PRIMARY KEY DEFAULT uuidv7(),
    idempotency_key VARCHAR(255) NOT NULL,
    -- SHA-256 от смысловых полей запроса, 32 байта
    request_hash    BYTEA NOT NULL,
    account_id      VARCHAR(64) NOT NULL,
    amount          NUMERIC(19, 2) NOT NULL,
    fee             NUMERIC(19, 2) NOT NULL,
    total           NUMERIC(19, 2) NOT NULL,
    currency        CHAR(3) NOT NULL,
    card_token      VARCHAR(64) NOT NULL,
    status          VARCHAR(16) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT payments_idempotency_key_unique
        UNIQUE (idempotency_key),
    CONSTRAINT payments_request_hash_length
        CHECK (octet_length(request_hash) = 32),
    CONSTRAINT payments_amounts_positive
        CHECK (amount > 0 AND fee >= 0 AND total = amount + fee),
    CONSTRAINT payments_status_check
        CHECK (status IN ('PENDING', 'COMPLETED', 'REJECTED'))
);
