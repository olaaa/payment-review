package com.example.payments.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Контейнеры для тестов: PostgreSQL 18 (нужен uuidv7()), Kafka и WireMock
 * вместо антифрода. Адреса PostgreSQL и Kafka Spring Boot берёт сам
 * через {@code @ServiceConnection}, адрес антифрода — из WireMock.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    static final int WIREMOCK_PORT = 8080;

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:18-alpine");
    }

    @Bean
    @ServiceConnection
    KafkaContainer kafka() {
        return new KafkaContainer("apache/kafka-native:4.1.1");
    }

    @Bean
    GenericContainer<?> antifraudWireMock() {
        return new GenericContainer<>("wiremock/wiremock:3.13.2")
                .withExposedPorts(WIREMOCK_PORT);
    }

    @Bean
    DynamicPropertyRegistrar antifraudBaseUrl(GenericContainer<?> antifraudWireMock) {
        return registry -> registry.add("antifraud.base-url",
                () -> wireMockBaseUrl(antifraudWireMock));
    }

    static String wireMockBaseUrl(GenericContainer<?> antifraudWireMock) {
        return "http://" + antifraudWireMock.getHost()
                + ":" + antifraudWireMock.getMappedPort(WIREMOCK_PORT);
    }
}
