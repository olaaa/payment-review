package com.example.payments.api.error;

import com.example.payments.api.PaymentController;
import com.example.payments.domain.exception.AntifraudUnavailableException;
import com.example.payments.domain.exception.IdempotencyKeyReusedException;
import com.example.payments.domain.exception.PaymentInProgressException;
import com.example.payments.domain.exception.PaymentNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Ошибки — в формате ProblemDetail (RFC 9457). Клиенту — общий текст,
 * подробности и стектрейс — в лог. Встроенные ошибки Spring MVC
 * (валидация, нет заголовка, кривой JSON) — 400 из базового класса.
 *
 * <p>Все статусы API платежей в одном месте:
 * <ul>
 *   <li>{@code 200 OK} — {@code GET /payments/{id}}: платёж найден.</li>
 *   <li>{@code 201 CREATED} — {@code POST /payments}: платёж проведён;
 *       заголовок {@code Location} с адресом платежа. Повтор с тем же
 *       ключом — тоже 201 и {@code Idempotent-Replayed: true}.</li>
 *   <li>{@code 400 BAD_REQUEST} — неверный запрос: не прошла валидация,
 *       нет заголовка {@code Idempotency-Key}, тело не разбирается как JSON.</li>
 *   <li>{@code 404 NOT_FOUND} — платежа с таким {@code id} нет.</li>
 *   <li>{@code 409 CONFLICT} — запрос с этим ключом ещё обрабатывается;
 *       заголовок {@code Retry-After}.</li>
 *   <li>{@code 422 UNPROCESSABLE_CONTENT} — запрос понятен, но выполнить
 *       его нельзя: ключ идемпотентности уже использован для других данных
 *       или антифрод отклонил платёж.</li>
 *   <li>{@code 500 INTERNAL_SERVER_ERROR} — непредвиденная ошибка сервиса.</li>
 *   <li>{@code 503 SERVICE_UNAVAILABLE} — антифрод недоступен, платёж не
 *       проведён; заголовок {@code Retry-After}, повторить с тем же ключом.</li>
 * </ul>
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(IdempotencyKeyReusedException.class)
    ProblemDetail handleKeyReused(IdempotencyKeyReusedException exception) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT,
                "Idempotency key reused",
                "Ключ идемпотентности уже использован для запроса с другими данными");
    }

    @ExceptionHandler(PaymentInProgressException.class)
    ResponseEntity<ProblemDetail> handleInProgress(PaymentInProgressException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .header(HttpHeaders.RETRY_AFTER, "1")
                .body(problem(HttpStatus.CONFLICT,
                        "Payment in progress",
                        "Запрос с этим ключом ещё обрабатывается, повторите позже"));
    }

    @ExceptionHandler(PaymentRejectedException.class)
    ResponseEntity<ProblemDetail> handleRejected(PaymentRejectedException exception) {
        ProblemDetail problemDetail = problem(HttpStatus.UNPROCESSABLE_CONTENT,
                "Payment rejected",
                "Платёж отклонён");
        problemDetail.setProperty("paymentId", exception.paymentId());
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .header(PaymentController.REPLAYED_HEADER, String.valueOf(exception.replayed()))
                .body(problemDetail);
    }

    @ExceptionHandler(AntifraudUnavailableException.class)
    ResponseEntity<ProblemDetail> handleAntifraudUnavailable(AntifraudUnavailableException exception) {
        log.warn("Антифрод недоступен", exception);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "10")
                .body(problem(HttpStatus.SERVICE_UNAVAILABLE,
                        "Service unavailable",
                        "Платёж временно невозможен, повторите с тем же ключом позже"));
    }

    @ExceptionHandler(PaymentNotFoundException.class)
    ProblemDetail handleNotFound(PaymentNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "Payment not found", "Платёж не найден");
    }

    /* Всё непредвиденное: стектрейс — в лог, клиенту — без подробностей */
    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception exception) {
        log.error("Необработанная ошибка", exception);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR,
                "Internal error",
                "Внутренняя ошибка");
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, detail);
        problemDetail.setTitle(title);
        return problemDetail;
    }
}
