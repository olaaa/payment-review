package com.example.payments.domain.exception;

import java.util.UUID;

public class PaymentNotFoundException extends RuntimeException {

    public PaymentNotFoundException(UUID paymentId) {
        super("Платёж " + paymentId + " не найден");
    }
}
