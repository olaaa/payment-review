package com.example.payments.domain.model;

import com.example.payments.domain.value.PaymentStatus;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Платёж в том виде, в каком он хранится в таблице {@code payments}.
 * Отпечаток запроса — массив, поэтому сравнивать его через
 * {@code Arrays.equals}, а не через {@code equals} записи.
 */
public record Payment(
        UUID id,
        String idempotencyKey,
        byte[] requestHash,
        String accountId,
        BigDecimal amount,
        BigDecimal fee,
        BigDecimal total,
        String currency,
        PaymentStatus status) {
}
