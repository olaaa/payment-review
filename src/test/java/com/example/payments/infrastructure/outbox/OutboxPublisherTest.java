package com.example.payments.infrastructure.outbox;

import static com.example.payments.support.PaymentJson.payment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import com.example.payments.support.AbstractIntegrationTest;
import com.example.payments.support.PaymentJson;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.testcontainers.kafka.KafkaContainer;

class OutboxPublisherTest extends AbstractIntegrationTest {

    @Autowired
    private KafkaContainer kafka;

    @Test
    void completedPaymentIsPublishedToKafkaWithPaymentIdAsKey() throws Exception {
        antifraud.approve();
        String paymentId = JsonPath.read(mockMvc.post().uri("/payments")
                .header("Idempotency-Key", "outbox-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payment("100.00"))
                .exchange()
                .getResponse()
                .getContentAsString(), "$.paymentId");

        List<ConsumerRecord<String, String>> received = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer = newConsumer()) {
            consumer.subscribe(List.of("payment-events"));
            await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
                consumer.poll(Duration.ofMillis(200))
                        .forEach(received::add);
                assertThat(received).anyMatch(record -> record.key().equals(paymentId));
            });
        }

        ConsumerRecord<String, String> event = received.stream()
                .filter(record -> record.key().equals(paymentId))
                .findFirst()
                .orElseThrow();
        assertThat((Double) JsonPath.read(event.value(), "$.total")).isEqualTo(101.50);
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertThat(publishedAtIsSet(paymentId)).isTrue());
    }

    private KafkaConsumer<String, String> newConsumer() {
        return new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class));
    }

    private boolean publishedAtIsSet(String paymentId) {
        return jdbcClient.sql("""
                        SELECT published_at IS NOT NULL
                        FROM outbox
                        WHERE aggregate_id = :paymentId
                        """)
                .param("paymentId", UUID.fromString(paymentId))
                .query(Boolean.class)
                .single();
    }
}
