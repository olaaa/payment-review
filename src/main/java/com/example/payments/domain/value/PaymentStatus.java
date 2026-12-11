package com.example.payments.domain.value;

public enum PaymentStatus {

    /* Ключ идемпотентности занят, проверка антифродом идёт */
    PENDING,

    /* Антифрод одобрил, событие записано в outbox */
    COMPLETED,

    /* Антифрод отклонил */
    REJECTED
}
