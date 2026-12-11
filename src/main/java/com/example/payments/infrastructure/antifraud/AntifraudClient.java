package com.example.payments.infrastructure.antifraud;

import com.example.payments.domain.exception.AntifraudUnavailableException;
import com.example.payments.domain.value.AntifraudDecision;
import com.example.payments.infrastructure.antifraud.dto.AntifraudCheck;
import com.example.payments.infrastructure.antifraud.dto.AntifraudResponse;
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

    private AntifraudDecision callAntifraud(AntifraudCheck antifraudCheck) {
        AntifraudResponse response = antifraudRestClient.post()
                .uri("/check")
                .body(antifraudCheck)
                .retrieve()
                .body(AntifraudResponse.class);
        /* Пустое тело не превращается в NullPointerException
           при распаковке Boolean, как в исходном коде */
        if (response == null || response.decision() == null) {
            throw new AntifraudEmptyResponseException();
        }
        return response.decision();
    }
}
