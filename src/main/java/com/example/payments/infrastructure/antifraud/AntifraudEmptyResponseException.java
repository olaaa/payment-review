package com.example.payments.infrastructure.antifraud;

/**
 * Антифрод ответил 2xx без решения. Считается сбоем вызова:
 * повторяется и учитывается Circuit Breaker.
 */
public class AntifraudEmptyResponseException extends RuntimeException {

    public AntifraudEmptyResponseException() {
        super("Антифрод вернул ответ без решения");
    }
}
