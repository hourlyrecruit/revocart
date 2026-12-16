
package com.revocart.catalogsearch.event.producer;

import com.revocart.catalogsearch.entity.OutboxEvent;
import com.revocart.catalogsearch.entity.OutboxEventStatus;
import com.revocart.catalogsearch.repository.OutboxEventRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
public class OutboxPublisherWorker {

    private static final Logger log =
            LoggerFactory.getLogger(OutboxPublisherWorker.class);

    private static final int MAX_RETRIES = 5;
    private static final int BATCH_SIZE = 100;
    private static final long ACK_TIMEOUT_SECONDS = 10;

    private final OutboxEventRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OutboxPublisherWorker(
            OutboxEventRepository outboxRepository,
            KafkaTemplate<String, String> kafkaTemplate
    ) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Scheduled(fixedDelay = 5000)
    public void publishPendingEvents() {

        List<OutboxEvent> events =
                outboxRepository.findTop100ByStatusOrderByCreatedAtAsc(
                        OutboxEventStatus.PENDING
                );

        for (OutboxEvent event : events) {
            publishEvent(event);
        }
    }

    @Transactional
    protected void publishEvent(OutboxEvent event) {

        try {

            kafkaTemplate.send(
                    event.getTopic(),
                    event.getAggregateId().toString(),
                    event.getPayload()
            ).get(
                    ACK_TIMEOUT_SECONDS,
                    TimeUnit.SECONDS
            );

            event.markPublished();

            outboxRepository.save(event);

            log.info(
                    "Published catalog outbox event: eventId={}, eventType={}, productId={}",
                    event.getId(),
                    event.getEventType(),
                    event.getAggregateId()
            );

        } catch (Exception exception) {

            event.recordFailure(
                    exception.getMessage(),
                    MAX_RETRIES
            );

            outboxRepository.save(event);

            if (event.getStatus() == OutboxEventStatus.FAILED) {

                log.error(
                        "Catalog outbox event permanently failed after {} attempts: eventId={}, eventType={}",
                        event.getRetryCount(),
                        event.getId(),
                        event.getEventType(),
                        exception
                );

            } else {

                log.warn(
                        "Catalog outbox event will be retried: attempt={}, eventId={}, eventType={}",
                        event.getRetryCount(),
                        event.getId(),
                        event.getEventType(),
                        exception
                );
            }
        }
    }
}
