CREATE TABLE outbox (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    aggregate_id UUID NOT NULL,
    event_type   VARCHAR(64) NOT NULL,
    payload      JSONB NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ
);

-- Публикатор ищет только неопубликованные события:
-- частичный индекс маленький и не растёт с историей
CREATE INDEX outbox_unpublished
    ON outbox (id)
    WHERE published_at IS NULL;
