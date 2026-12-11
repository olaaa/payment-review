package com.example.payments.infrastructure.outbox;

import java.util.UUID;

/**
 * Строка таблицы {@code outbox}: событие, ещё не опубликованное в Kafka.
 *
 * @param aggregateId идентификатор платежа — ключ сообщения Kafka:
 *                    события одного платежа попадают в одну партицию по порядку
 */
public record OutboxEvent(
        long id,
        UUID aggregateId,
        String eventType,
        String payload) {
}
