package com.example.payments;

import com.example.payments.support.AntifraudStub;
import com.example.payments.support.TestcontainersConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.containers.GenericContainer;

/**
 * Локальный запуск на контейнерах: {@code mvn spring-boot:test-run}.
 * Антифрод-заглушка одобряет все платежи.
 */
public class TestPaymentReviewApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication
                .from(PaymentReviewApplication::main)
                .with(TestcontainersConfiguration.class)
                .run(args)
                .getApplicationContext();
        GenericContainer<?> antifraudWireMock =
                context.getBean("antifraudWireMock", GenericContainer.class);
        new AntifraudStub(antifraudWireMock).approve();
    }
}
