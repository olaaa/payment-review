package com.example.payments.application.service;

import com.example.payments.application.support.FeeCalculator;
import com.example.payments.application.support.RequestFingerprint;
import com.example.payments.domain.exception.AntifraudUnavailableException;
import com.example.payments.domain.exception.IdempotencyKeyReusedException;
import com.example.payments.domain.exception.PaymentInProgressException;
import com.example.payments.domain.exception.PaymentNotFoundException;
import com.example.payments.domain.model.NewPayment;
import com.example.payments.domain.model.Payment;
import com.example.payments.domain.model.PaymentResult;
import com.example.payments.domain.value.AntifraudDecision;
import com.example.payments.domain.value.PaymentStatus;
import com.example.payments.infrastructure.antifraud.AntifraudClient;
import com.example.payments.infrastructure.antifraud.dto.AntifraudCheck;
import com.example.payments.infrastructure.repository.PaymentRepository;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Платёж с идемпотентностью.
 *
 * <ol>
 *   <li>Занять ключ: вставить платёж в статусе PENDING вместе с отпечатком запроса.</li>
 *   <li>Ключ уже занят — вернуть сохранённый результат, конфликт отпечатков
 *       или «ещё обрабатывается».</li>
 *   <li>Проверить в антифроде — вне транзакции.</li>
 *   <li>Отказ — статус REJECTED; одобрение — короткая транзакция:
 *       статус COMPLETED и событие в outbox.</li>
 * </ol>
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final PaymentCompleter paymentCompleter;
    private final AntifraudClient antifraudClient;
    private final FeeCalculator feeCalculator;

    public PaymentService(
            PaymentRepository paymentRepository,
            PaymentCompleter paymentCompleter,
            AntifraudClient antifraudClient,
            FeeCalculator feeCalculator) {
        this.paymentRepository = paymentRepository;
        this.paymentCompleter = paymentCompleter;
        this.antifraudClient = antifraudClient;
        this.feeCalculator = feeCalculator;
    }

    public PaymentResult pay(String idempotencyKey, NewPayment newPayment) {
        byte[] requestHash = RequestFingerprint.of(newPayment);
        BigDecimal fee = feeCalculator.feeFor(newPayment.amount());
        BigDecimal total = newPayment.amount().add(fee);

        Optional<UUID> claimedPaymentId = paymentRepository.claim(
                idempotencyKey, requestHash, newPayment, fee, total);
        if (claimedPaymentId.isEmpty()) {
            return replay(idempotencyKey, requestHash);
        }
        UUID paymentId = claimedPaymentId.get();

        AntifraudDecision decision;
        try {
            decision = antifraudClient.check(new AntifraudCheck(
                    paymentId,
                    newPayment.accountId(),
                    total,
                    newPayment.currency(),
                    newPayment.cardToken()));
        } catch (AntifraudUnavailableException exception) {
            /* Проверка не состоялась — ключ свободен для повтора */
            paymentRepository.releaseClaim(paymentId);
            throw exception;
        }

        if (decision == AntifraudDecision.REJECTED) {
            paymentRepository.finish(paymentId, PaymentStatus.REJECTED);
            log.info("Платёж {} отклонён антифродом, accountId={}",
                    paymentId, newPayment.accountId());
        } else {
            paymentCompleter.complete(paymentId);
            log.info("Платёж {} проведён, accountId={}, total={} {}",
                    paymentId, newPayment.accountId(), total, newPayment.currency());
        }
        return new PaymentResult(load(paymentId), false);
    }

    public Payment findPayment(UUID paymentId) {
        return load(paymentId);
    }

    /**
     * Повторный запрос: {@link PaymentRepository#claim} не вставил строку,
     * потому что платёж с этим ключом идемпотентности уже есть.
     * Метод решает, что ответить, не вызывая антифрод повторно:
     * <ol>
     *   <li>Найти платёж по ключу. Если строки нет — между вставкой
     *       и поиском первый запрос успел освободить ключ (антифрод был
     *       недоступен): {@link PaymentInProgressException}, клиент повторит.</li>
     *   <li>Сравнить отпечатки запросов. Разные — ключ использован
     *       для другой операции: {@link IdempotencyKeyReusedException}, ответ 422.</li>
     *   <li>Платёж ещё в статусе PENDING — первый запрос не закончился:
     *       {@link PaymentInProgressException}, ответ 409.</li>
     *   <li>Иначе вернуть сохранённый платёж с пометкой «повтор»:
     *       COMPLETED даст 201, REJECTED — тот же отказ 422.</li>
     * </ol>
     */
    private PaymentResult replay(String idempotencyKey, byte[] requestHash) {
        /* Строки может не быть: первый запрос освободил ключ,
           потому что антифрод был недоступен */
        Payment storedPayment = paymentRepository.findByIdempotencyKey(idempotencyKey)
                .orElseThrow(() -> new PaymentInProgressException(idempotencyKey));
        if (!Arrays.equals(storedPayment.requestHash(), requestHash)) {
            throw new IdempotencyKeyReusedException(idempotencyKey);
        }
        if (storedPayment.status() == PaymentStatus.PENDING) {
            throw new PaymentInProgressException(idempotencyKey);
        }
        return new PaymentResult(storedPayment, true);
    }

    private Payment load(UUID paymentId) {
        return paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }
}
