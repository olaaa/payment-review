package com.example.payments.api.error;

import java.util.UUID;

/**
 * Антифрод отклонил платёж. Платёж сохранён в статусе REJECTED,
 * повтор с тем же ключом вернёт тот же отказ.
 */
public class PaymentRejectedException extends RuntimeException {

    private final UUID paymentId;
    private final boolean replayed;

    public PaymentRejectedException(UUID paymentId, boolean replayed) {
        super("Платёж " + paymentId + " отклонён");
        this.paymentId = paymentId;
        this.replayed = replayed;
    }

    public UUID paymentId() {
        return paymentId;
    }

    public boolean replayed() {
        return replayed;
    }
}
