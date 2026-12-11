package com.example.payments.api.dto;

import com.example.payments.domain.model.Payment;
import com.example.payments.domain.value.PaymentStatus;
import java.math.BigDecimal;
import java.util.UUID;

public record PaymentResponse(
        UUID paymentId,
        PaymentStatus status,
        BigDecimal amount,
        BigDecimal fee,
        BigDecimal total,
        String currency) {

    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.id(),
                payment.status(),
                payment.amount(),
                payment.fee(),
                payment.total(),
                payment.currency());
    }
}
