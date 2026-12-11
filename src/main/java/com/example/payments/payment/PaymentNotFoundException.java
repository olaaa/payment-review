package com.example.payments.payment;

import java.util.UUID;

public class PaymentNotFoundException extends RuntimeException {

    public PaymentNotFoundException(UUID paymentId) {
        super("Платёж " + paymentId + " не найден");
    }
}
