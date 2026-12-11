package com.example.payments.infrastructure.antifraud.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Запрос в антифрод. Вместо номера карты — токен.
 */
public record AntifraudCheck(
        UUID paymentId,
        String accountId,
        BigDecimal total,
        String currency,
        String cardToken) {
}
