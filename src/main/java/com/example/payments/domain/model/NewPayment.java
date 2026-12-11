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

    /* Токен печатается замаскированным: record по умолчанию выводит все поля */
    @Override
    public String toString() {
        return "NewPayment[accountId=" + accountId
                + ", amount=" + amount
                + ", currency=" + currency
                + ", cardToken=****" + lastFour(cardToken) + "]";
    }

    private static String lastFour(String value) {
        if (value == null || value.length() <= 4) {
            return "";
        }
        return value.substring(value.length() - 4);
    }
}
