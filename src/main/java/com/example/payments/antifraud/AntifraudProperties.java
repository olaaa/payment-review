package com.example.payments.antifraud;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Адрес антифрода и тайм-ауты вызова. Без тайм-аута медленный антифрод
 * держал бы поток запроса сколь угодно долго.
 */
@Validated
@ConfigurationProperties("antifraud")
public record AntifraudProperties(
        @NotBlank String baseUrl,
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout) {
}
