package com.example.payments.infrastructure.outbox;

import java.util.UUID;

/**
 * Строка таблицы {@code outbox}: событие, ещё не опубликованное в Kafka.
 *
 * <p>Таблица outbox универсальная: обычно она одна на сервис и хранит события
 * разных агрегатов (в терминах DDD — групп объектов, которые меняются как
 * одно целое: платёж, возврат, выплата). Поэтому колонка называется
 * {@code aggregate_id}, а не {@code payment_id}. В этом сервисе агрегат
 * один — платёж; при втором агрегате понадобится ещё колонка
 * {@code aggregate_type}.
 *
 * @param aggregateId идентификатор агрегата, здесь — платежа. Ключ сообщения
 *                    Kafka: события одного агрегата попадают в одну партицию
 *                    по порядку
 */
public record OutboxEvent(
        long id,
        UUID aggregateId,
        String eventType,
        String payload) {
}
