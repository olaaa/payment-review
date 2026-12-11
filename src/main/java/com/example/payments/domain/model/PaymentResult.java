package com.example.payments.domain.model;

/**
 * Итог запроса на платёж.
 *
 * @param replayed true — это повтор: платёж уже был проведён или отклонён
 *                 по этому ключу, и возвращается сохранённый результат
 */
public record PaymentResult(Payment payment, boolean replayed) {
}
