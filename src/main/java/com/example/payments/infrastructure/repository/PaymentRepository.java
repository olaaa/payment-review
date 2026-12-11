package com.example.payments.infrastructure.repository;

import com.example.payments.domain.model.NewPayment;
import com.example.payments.domain.model.Payment;
import com.example.payments.domain.value.PaymentStatus;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class PaymentRepository {

    private static final String SELECT_PAYMENT = """
            SELECT id, idempotency_key, request_hash, account_id,
                   amount, fee, total, currency, status
            FROM payments
            """;

    private final JdbcClient jdbcClient;

    public PaymentRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Занять ключ идемпотентности: вставить платёж в статусе PENDING.
     * Вставка атомарна, поэтому из двух одновременных запросов с одним
     * ключом строку вставит ровно один.
     *
     * <p>{@code RETURNING} отдаёт только строки, которые этот запрос сам
     * вставил, изменил или удалил. При конфликте с {@code DO NOTHING}
     * строк нет — отсюда пустой {@code Optional}, а не {@code null}.
     *
     * @return идентификатор нового платежа или пусто, если ключ уже занят
     */
    public Optional<UUID> claim(
            String idempotencyKey,
            byte[] requestHash,
            NewPayment newPayment,
            BigDecimal fee,
            BigDecimal total) {
        return jdbcClient.sql("""
                        INSERT INTO payments (idempotency_key, request_hash,
                            account_id, amount, fee, total, currency,
                            card_token, status)
                        VALUES (:idempotencyKey, :requestHash,
                            :accountId, :amount, :fee, :total, :currency,
                            :cardToken, 'PENDING')
                        ON CONFLICT (idempotency_key) DO NOTHING
                        RETURNING id
                        """)
                .param("idempotencyKey", idempotencyKey)
                .param("requestHash", requestHash)
                .param("accountId", newPayment.accountId())
                .param("amount", newPayment.amount())
                .param("fee", fee)
                .param("total", total)
                .param("currency", newPayment.currency())
                .param("cardToken", newPayment.cardToken())
                .query(UUID.class)
                .optional();
    }

    public Optional<Payment> findById(UUID paymentId) {
        return jdbcClient.sql(SELECT_PAYMENT + "WHERE id = :paymentId")
                .param("paymentId", paymentId)
                .query(Payment.class)
                .optional();
    }

    public Optional<Payment> findByIdempotencyKey(String idempotencyKey) {
        return jdbcClient.sql(SELECT_PAYMENT + "WHERE idempotency_key = :idempotencyKey")
                .param("idempotencyKey", idempotencyKey)
                .query(Payment.class)
                .optional();
    }

    /**
     * Перевести платёж из PENDING в новый статус.
     *
     * @return 1, если статус сменился; 0, если платёж уже не в PENDING
     */
    public int finish(UUID paymentId, PaymentStatus newStatus) {
        return jdbcClient.sql("""
                        UPDATE payments
                        SET status = :newStatus,
                            updated_at = now()
                        WHERE id = :paymentId
                          AND status = 'PENDING'
                        """)
                .param("newStatus", newStatus.name())
                .param("paymentId", paymentId)
                .update();
    }

    /**
     * Освободить ключ, если проверку провести не удалось
     * (антифрод недоступен): клиент повторит запрос с тем же ключом.
     */
    public int releaseClaim(UUID paymentId) {
        return jdbcClient.sql("""
                        DELETE FROM payments
                        WHERE id = :paymentId
                          AND status = 'PENDING'
                        """)
                .param("paymentId", paymentId)
                .update();
    }
}
