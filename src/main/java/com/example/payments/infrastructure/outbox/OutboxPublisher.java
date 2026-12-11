package com.example.payments.infrastructure.outbox;

import com.example.payments.config.OutboxProperties;
import com.example.payments.infrastructure.repository.OutboxRepository;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Публикатор Transactional Outbox: по расписанию переносит события
 * из таблицы {@code outbox} в Kafka.
 *
 * <p>Гарантия — «как минимум один раз»: если Kafka приняла сообщение,
 * а отметка {@code published_at} не записалась, событие уйдёт повторно.
 * Потребители обязаны быть идемпотентными.
 */
@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final TransactionTemplate transactionTemplate;
    private final OutboxProperties outboxProperties;

    public OutboxPublisher(
            OutboxRepository outboxRepository,
            KafkaTemplate<String, String> kafkaTemplate,
            TransactionTemplate transactionTemplate,
            OutboxProperties outboxProperties) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.transactionTemplate = transactionTemplate;
        this.outboxProperties = outboxProperties;
    }

    @Scheduled(fixedDelayString = "${outbox.publish-interval-ms:1000}")
    public void publishPending() {
        transactionTemplate.executeWithoutResult(transactionStatus -> {
            List<OutboxEvent> events =
                    outboxRepository.lockUnpublished(outboxProperties.batchSize());
            if (events.isEmpty()) {
                return;
            }
            for (OutboxEvent event : events) {
                send(event);
            }
            outboxRepository.markPublished(events.stream()
                    .map(OutboxEvent::id)
                    .toList());
            log.debug("Опубликовано событий: {}", events.size());
        });
    }

    /* Ждём подтверждения Kafka: ошибка откатит транзакцию,
       и пачка будет опубликована на следующем проходе */
    private void send(OutboxEvent event) {
        try {
            kafkaTemplate.send(
                            outboxProperties.topic(),
                            event.aggregateId().toString(),
                            event.payload())
                    .get(outboxProperties.sendTimeout().toMillis(),
                            TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Публикация прервана", exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new IllegalStateException(
                    "Kafka не подтвердила событие " + event.id(), exception);
        }
    }
}
