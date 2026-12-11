package com.example.payments.payment;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Настройки платежа.
 *
 * @param feeRate доля комиссии: 0.015 — это 1,5% от суммы.
 *                Вместо магического числа 1.015 в коде контроллера
 */
@Validated
@ConfigurationProperties("payment")
public record PaymentProperties(
        @NotNull @DecimalMin("0") BigDecimal feeRate) {
}
