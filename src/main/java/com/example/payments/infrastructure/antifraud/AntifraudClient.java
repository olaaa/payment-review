package com.example.payments.infrastructure.antifraud;

import com.example.payments.domain.exception.AntifraudUnavailableException;
import com.example.payments.domain.value.AntifraudDecision;
import com.example.payments.infrastructure.antifraud.dto.AntifraudCheck;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Клиент антифрода: тайм-ауты в {@link AntifraudClientConfig},
 * повтор с паузой и Circuit Breaker — Resilience4j, настройки в application.yml
 * (экземпляры {@code antifraud}).
 *
 * <p>Обёртки собраны в коде, а не аннотациями: так виден порядок
 * (повтор снаружи, Circuit Breaker внутри — каждая попытка учитывается)
 * и нет ловушки самовызова прокси.
 */
@Component
public class AntifraudClient {

    private static final String INSTANCE_NAME = "antifraud";

    private final RestClient antifraudRestClient;
    private final CircuitBreaker circuitBreaker;
    private final Retry retry;

    public AntifraudClient(
            RestClient antifraudRestClient,
            CircuitBreakerRegistry circuitBreakerRegistry,
            RetryRegistry retryRegistry) {
        this.antifraudRestClient = antifraudRestClient;
        this.circuitBreaker = circuitBreakerRegistry.circuitBreaker(INSTANCE_NAME);
        this.retry = retryRegistry.retry(INSTANCE_NAME);
    }

    /**
     * Спросить решение антифрода. Цифры — из application.yml, экземпляры
     * {@code antifraud}.
     *
     * <p><b>Обёртки.</b> Три {@link Supplier}, каждый следующий оборачивает
     * предыдущий: {@code call} — один HTTP-вызов; {@code withCircuitBreaker} —
     * вызов через Circuit Breaker; {@code withRetry} — всё это с повторами.
     * Вызов {@code withRetry.get()} раскручивает цепочку снаружи внутрь:
     * Retry → Circuit Breaker → HTTP. Поэтому Circuit Breaker видит
     * каждую попытку отдельно, а не один итог трёх попыток.
     *
     * <p><b>Тайм-ауты одной попытки</b> ({@link AntifraudClientConfig}):
     * установка соединения — до 1 с, ожидание ответа — до 2 с.
     * Превышение — {@code ResourceAccessException}.
     *
     * <p><b>Повторы (Retry).</b>
     * <ul>
     *   <li>Попыток всего 3: первая и два повтора ({@code max-attempts: 3}).</li>
     *   <li>Пауза растёт экспоненциально: 200 мс перед второй попыткой,
     *       400 мс перед третьей ({@code wait-duration: 200ms},
     *       множитель 2).</li>
     *   <li>Повторяются только сбои, которые могут пройти сами: сеть
     *       и тайм-ауты ({@code ResourceAccessException}), ответы 5xx
     *       ({@code HttpServerErrorException}), пустой ответ
     *       ({@link AntifraudEmptyResponseException}). Ответ 4xx не
     *       повторяется: тот же запрос получит тот же отказ. Открытый
     *       Circuit Breaker тоже не повторяется.</li>
     *   <li>Худший случай по времени: три тайм-аута ответа по 2 с и паузы
     *       0,2 + 0,4 с — около 6,6 с.</li>
     * </ul>
     *
     * <p><b>Circuit Breaker.</b>
     * <ul>
     *   <li>CLOSED (замкнут, вызовы идут): считает исходы последних
     *       10 вызовов ({@code sliding-window-size: 10}, окно по числу
     *       вызовов). Неудача — любое исключение, в том числе 4xx.</li>
     *   <li>Размыкается (OPEN), когда в окне не меньше 5 вызовов
     *       ({@code minimum-number-of-calls: 5}) и неудачных среди них
     *       50% и больше ({@code failure-rate-threshold: 50}). Пример:
     *       два платежа подряд по три неудачные попытки — 6 неудач
     *       из 6, цепь разомкнута.</li>
     *   <li>OPEN 10 с ({@code wait-duration-in-open-state: 10s}): вызовы
     *       в антифрод не идут, сразу {@code CallNotPermittedException}.</li>
     *   <li>После 10 с следующий вызов переводит в HALF_OPEN (полуоткрыт):
     *       пропускаются 2 пробных вызова
     *       ({@code permitted-number-of-calls-in-half-open-state: 2}).
     *       Неудачных 50% и больше — снова OPEN на 10 с, иначе CLOSED.</li>
     * </ul>
     *
     * <p><b>Итог.</b> Решение получено — вернуть его. Нет решения после всех
     * попыток или цепь разомкнута — {@link AntifraudUnavailableException}:
     * платёж не проводится (fail-closed), клиент получит 503.
     */
    public AntifraudDecision check(AntifraudCheck antifraudCheck) {
        Supplier<AntifraudDecision> call = () -> callAntifraud(antifraudCheck);
        Supplier<AntifraudDecision> withCircuitBreaker =
                CircuitBreaker.decorateSupplier(circuitBreaker, call);
        Supplier<AntifraudDecision> withRetry =
                Retry.decorateSupplier(retry, withCircuitBreaker);
        try {
            return withRetry.get();
        } catch (CallNotPermittedException
                 | RestClientException
                 | AntifraudEmptyResponseException exception) {
            /* Fail-closed: без решения антифрода платёж не проводится */
            throw new AntifraudUnavailableException(exception);
        }
    }

    /* Контракт антифрода чужой и не меняется: в ответе true или false.
       Внутри сервиса ответ переводится в AntifraudDecision */
    private AntifraudDecision callAntifraud(AntifraudCheck antifraudCheck) {
        Boolean approved = antifraudRestClient.post()
                .uri("/check")
                .body(antifraudCheck)
                .retrieve()
                .body(Boolean.class);
        /* Пустое тело — null; в исходном коде здесь был
           NullPointerException при распаковке !approved */
        if (approved == null) {
            throw new AntifraudEmptyResponseException();
        }
        if (approved) {
            return AntifraudDecision.APPROVED;
        }
        return AntifraudDecision.REJECTED;
    }
}
