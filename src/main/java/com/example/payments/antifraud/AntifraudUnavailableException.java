package com.example.payments.antifraud;

/**
 * Решение антифрода получить не удалось: тайм-ауты, ошибки 5xx после
 * всех повторов или открытый Circuit Breaker.
 */
public class AntifraudUnavailableException extends RuntimeException {

    public AntifraudUnavailableException(Throwable cause) {
        super("Антифрод недоступен", cause);
    }
}
