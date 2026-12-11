package com.example.payments.infrastructure.repository;

import com.example.payments.infrastructure.outbox.OutboxEvent;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Таблица outbox. Она универсальная — для событий любых агрегатов сервиса
 * (см. {@link OutboxEvent}); в этом сервисе агрегат только один — платёж.
 */
@Repository
public class OutboxRepository {

    private final JdbcClient jdbcClient;

    public OutboxRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Записать событие «платёж проведён». Вызывается в той же транзакции,
     * что и смена статуса платежа: событие появится тогда и только тогда,
     * когда закоммитится платёж. Тело события собирает сама база.
     */
    public void addPaymentCompleted(UUID paymentId) {
        jdbcClient.sql("""
                        INSERT INTO outbox (aggregate_id, event_type, payload)
                        SELECT id,
                               'PAYMENT_COMPLETED',
                               jsonb_build_object(
                                   'paymentId', id,
                                   'accountId', account_id,
                                   'amount', amount,
                                   'fee', fee,
                                   'total', total,
                                   'currency', currency)
                        FROM payments
                        WHERE id = :paymentId
                        """)
                .param("paymentId", paymentId)
                .update();
    }

    /**
     * Взять пачку неопубликованных событий и заблокировать их до конца
     * транзакции. SKIP LOCKED: второй экземпляр сервиса возьмёт другие строки,
     * а не будет ждать.
     */
    public List<OutboxEvent> lockUnpublished(int batchSize) {
        return jdbcClient.sql("""
                        SELECT id, aggregate_id, event_type, payload::text AS payload
                        FROM outbox
                        WHERE published_at IS NULL
                        ORDER BY id
                        LIMIT :batchSize
                        FOR UPDATE SKIP LOCKED
                        """)
                .param("batchSize", batchSize)
                .query(OutboxEvent.class)
                .list();
    }

    public void markPublished(List<Long> eventIds) {
        jdbcClient.sql("""
                        UPDATE outbox
                        SET published_at = now()
                        WHERE id IN (:eventIds)
                        """)
                .param("eventIds", eventIds)
                .update();
    }
}
