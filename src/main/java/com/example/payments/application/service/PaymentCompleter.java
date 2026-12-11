package com.example.payments.application.service;

import com.example.payments.domain.value.PaymentStatus;
import com.example.payments.infrastructure.repository.OutboxRepository;
import com.example.payments.infrastructure.repository.PaymentRepository;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Проведение платежа — отдельный бин, чтобы {@code @Transactional}
 * вызывался через прокси, а не через {@code this}.
 *
 * <p>В транзакции только работа с базой: смена статуса и запись события
 * в outbox. Сетевых вызовов внутри нет.
 */
@Component
public class PaymentCompleter {

    private final PaymentRepository paymentRepository;
    private final OutboxRepository outboxRepository;

    public PaymentCompleter(
            PaymentRepository paymentRepository,
            OutboxRepository outboxRepository) {
        this.paymentRepository = paymentRepository;
        this.outboxRepository = outboxRepository;
    }

    @Transactional
    public void complete(UUID paymentId) {
        int updatedRows = paymentRepository.finish(paymentId, PaymentStatus.COMPLETED);
        if (updatedRows == 0) {
            throw new IllegalStateException(
                    "Платёж " + paymentId + " уже не в статусе PENDING");
        }
        outboxRepository.addPaymentCompleted(paymentId);
    }
}
