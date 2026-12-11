package com.example.payments.domain.exception;

/**
 * Запрос с этим ключом ещё обрабатывается: повтор пришёл раньше,
 * чем закончился первый.
 */
public class PaymentInProgressException extends RuntimeException {

    public PaymentInProgressException(String idempotencyKey) {
        super("Платёж с ключом " + idempotencyKey + " ещё обрабатывается");
    }
}
