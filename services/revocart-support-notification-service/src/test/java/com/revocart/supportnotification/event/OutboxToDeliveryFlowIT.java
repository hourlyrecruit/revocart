package com.revocart.supportnotification.event;

import com.revocart.common.event.EventEnvelope;
import com.revocart.supportnotification.entity.ProcessedEvent;
import com.revocart.supportnotification.repository.NotificationDeliveryJpaRepository;
import com.revocart.supportnotification.repository.ProcessedEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.ConfluentKafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = "eureka.client.enabled=false")
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
class OutboxToDeliveryFlowIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Container
    @ServiceConnection
    static ConfluentKafkaContainer kafka = new ConfluentKafkaContainer(
            org.testcontainers.utility.DockerImageName.parse("confluentinc/cp-kafka:7.7.1"))
            .withStartupTimeout(java.time.Duration.ofMinutes(2));

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @Autowired
    private NotificationDeliveryJpaRepository deliveryRepository;

    @Test
    void outboxEventPublishedToKafkaResultsInDeliveryRow() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID relatedId = UUID.randomUUID();

        EventEnvelope envelope = new EventEnvelope(
                eventId, "NotificationRequested", "1.0", Instant.now(),
                "revocart-order-fulfillment-service", "corr-1", userId.toString(), "trace-1",
                Map.of(
                        "userId", userId.toString(),
                        "type", "ORDER_CANCELLED",
                        "title", "Order updated",
                        "message", "Your order is now CANCELLED.",
                        "relatedEntityType", "ORDER",
                        "relatedEntityId", relatedId.toString(),
                        "recipientEmail", "buyer@example.com",
                        "critical", false
                )
        );

        long deliveriesBefore = deliveryRepository.count();
        long processedBefore = processedEventRepository.count();

        kafkaTemplate.send("revocart.notifications.v1", objectMapper.writeValueAsString(envelope)).get(10, TimeUnit.SECONDS);

        boolean delivered = false;
        for (int i = 0; i < 60; i++) {
            if (processedEventRepository.count() > processedBefore
                    && deliveryRepository.count() > deliveriesBefore) {
                delivered = true;
                break;
            }
            Thread.sleep(500);
        }

        assertThat(delivered).isTrue();
        assertThat(processedEventRepository.existsById(
                new ProcessedEvent.ProcessedEventId(eventId, "revocart-support-notification-service")))
                .isTrue();
    }
}