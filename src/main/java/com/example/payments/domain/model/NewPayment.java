package com.example.payments.domain.model;

import java.math.BigDecimal;

/**
 * Данные нового платежа, уже проверенные валидацией на входе.
 *
 * @param cardToken токен карты от сервиса токенизации — номер карты
 *                  в этот сервис не попадает (требование PCI DSS)
 */
public record NewPayment(
        String accountId,
        BigDecimal amount,
        String currency,
        String cardToken) {
}
