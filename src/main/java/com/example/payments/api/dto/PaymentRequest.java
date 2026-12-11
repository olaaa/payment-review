package com.example.payments.api.dto;

import com.example.payments.domain.model.NewPayment;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Тело запроса на платёж.
 *
 * @param amount    сумма без комиссии; деньги — BigDecimal, не double;
 *                  не больше двух знаков после запятой
 * @param currency  код валюты ISO 4217, например RUB
 * @param cardToken токен карты от сервиса токенизации, а не номер карты
 */
public record PaymentRequest(
        @NotBlank @Size(max = 64) String accountId,
        @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal amount,
        @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
        @NotBlank @Size(max = 64) String cardToken) {

    public NewPayment toNewPayment() {
        return new NewPayment(accountId, amount, currency, cardToken);
    }

    /* Токен в логах — только последние 4 символа */
    @Override
    public String toString() {
        return toNewPayment().toString();
    }
}
