package com.example.payments.outbox;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param topic       топик Kafka для событий о платежах
 * @param batchSize   сколько событий публиковать за один проход
 * @param sendTimeout сколько ждать подтверждения от Kafka на одно событие
 */
@Validated
@ConfigurationProperties("outbox")
public record OutboxProperties(
        @NotBlank String topic,
        @Positive int batchSize,
        @NotNull Duration sendTimeout) {
}
