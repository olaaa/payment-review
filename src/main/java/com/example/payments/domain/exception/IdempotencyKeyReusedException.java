package com.example.payments.domain.exception;

/**
 * Ключ идемпотентности уже использован для запроса с другими данными.
 */
public class IdempotencyKeyReusedException extends RuntimeException {

    public IdempotencyKeyReusedException(String idempotencyKey) {
        super("Ключ идемпотентности " + idempotencyKey
                + " уже использован для другого запроса");
    }
}
