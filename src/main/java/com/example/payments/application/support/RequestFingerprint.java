package com.example.payments.application.support;

import com.example.payments.domain.model.NewPayment;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Отпечаток запроса: SHA-256 от полей, которые определяют операцию.
 * Хранится рядом с ключом идемпотентности и отличает честный повтор
 * (тот же ключ, те же данные) от ошибки клиента (тот же ключ, другие данные).
 */
public final class RequestFingerprint {

    private RequestFingerprint() {
    }

    /**
     * Считается по смысловым полям, а не по сырому JSON: порядок полей
     * и пробелы в JSON не должны менять отпечаток.
     */
    public static byte[] of(NewPayment newPayment) {
        /* UNNECESSARY — не округление, а проверка: сумма с тремя знаками
           после запятой бросит ArithmeticException. 100 и 100.00 дают
           одну и ту же строку */
        String canonical = newPayment.accountId()
                + "|" + newPayment.amount()
                        .setScale(2, RoundingMode.UNNECESSARY)
                        .toPlainString()
                + "|" + newPayment.currency()
                + "|" + newPayment.cardToken();
        /* 32 байта, в базе — BYTEA */
        return sha256(canonical);
    }

    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            /* SHA-256 обязан поддерживаться любой JVM */
            throw new IllegalStateException(exception);
        }
    }
}
