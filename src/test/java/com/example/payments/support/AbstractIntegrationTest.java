package com.example.payments.support;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.containers.GenericContainer;

/**
 * Общая основа интеграционных тестов: полный контекст на контейнерах,
 * чистые таблицы, сброшенные заглушки и Circuit Breaker перед каждым тестом.
 */
@SpringBootTest(properties = {
        "outbox.publish-interval-ms=200",
        "antifraud.read-timeout=500ms",
        "resilience4j.retry.instances.antifraud.wait-duration=20ms"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public abstract class AbstractIntegrationTest {

    @Autowired
    protected MockMvcTester mockMvc;

    @Autowired
    protected JdbcClient jdbcClient;

    @Autowired
    private GenericContainer<?> antifraudWireMock;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    protected AntifraudStub antifraud;

    @BeforeEach
    void resetState() {
        antifraud = new AntifraudStub(antifraudWireMock);
        antifraud.reset();
        circuitBreakerRegistry.circuitBreaker("antifraud").reset();
        jdbcClient.sql("DELETE FROM outbox").update();
        jdbcClient.sql("DELETE FROM payments").update();
    }
}
