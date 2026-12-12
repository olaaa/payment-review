package com.example.payments.infrastructure.antifraud;

/**
 * Антифрод ответил 2xx с пустым телом вместо true или false. Считается сбоем вызова:
 * повторяется и учитывается Circuit Breaker.
 */
public class AntifraudEmptyResponseException extends RuntimeException {

    public AntifraudEmptyResponseException() {
        super("Антифрод вернул ответ без решения");
    }
}
