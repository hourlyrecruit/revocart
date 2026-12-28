package com.revocart.supportnotification.event.consumer;

import com.revocart.supportnotification.dto.request.CreateNotificationRequest;
import com.revocart.supportnotification.entity.ProcessedEvent;
import com.revocart.common.event.EventEnvelope;
import com.revocart.supportnotification.repository.ProcessedEventRepository;
import com.revocart.supportnotification.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

@Component
public class NotificationRequestedConsumer {

    private static final Logger log = LoggerFactory.getLogger(NotificationRequestedConsumer.class);
    private static final String CONSUMER_GROUP = "revocart-support-notification-service";

    private final ObjectMapper objectMapper;
    private final ProcessedEventRepository processedEventRepository;
    private final NotificationService notificationService;

    public NotificationRequestedConsumer(ObjectMapper objectMapper,
                                        ProcessedEventRepository processedEventRepository,
                                        NotificationService notificationService) {
        this.objectMapper = objectMapper;
        this.processedEventRepository = processedEventRepository;
        this.notificationService = notificationService;
    }

    @KafkaListener(
            topics = "${revocart.supportnotification.topics.notifications:revocart.notifications.v1}",
            groupId = "${spring.application.name}",
            autoStartup = "${revocart.supportnotification.kafka.consumer-enabled:true}"
    )
    @Transactional
    public void onNotificationEvent(String rawMessage) {
        try {
        EventEnvelope envelope;
        try {
            envelope = objectMapper.readValue(rawMessage, EventEnvelope.class);
        } catch (tools.jackson.core.JacksonException exception) {
            log.warn("Consumer received invalid JSON: {}", exception.getMessage());
            throw exception;
        }
        if (envelope != null && envelope.correlationId() != null && !envelope.correlationId().isBlank()) {
            org.slf4j.MDC.put("correlationId", envelope.correlationId());
        }

        if (envelope == null || envelope.eventId() == null) {
            log.warn("Consumer received an event without eventId");
            throw new IllegalArgumentException("Event envelope is missing eventId");
        }
        if (!"NotificationRequested".equals(envelope.eventType())) {
            log.warn("Consumer received unsupported eventType={}", envelope.eventType());
            throw new IllegalArgumentException("Unsupported event type: " + envelope.eventType());
        }

        Map<String, Object> payload = envelope.payload();
        if (payload == null) {
            throw new IllegalArgumentException("NotificationRequested event is missing payload");
        }

        Object rawUserId = payload.get("userId");
        if (rawUserId == null) {
            throw new IllegalArgumentException("NotificationRequested event is missing userId");
        }
        UUID userId;
        try {
            userId = UUID.fromString(String.valueOf(rawUserId).trim());
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("NotificationRequested event has malformed userId: " + rawUserId, exception);
        }

        String type = String.valueOf(payload.getOrDefault("type", "NOTIFICATION"));
        String title = String.valueOf(payload.getOrDefault("title", ""));
        String message = String.valueOf(payload.getOrDefault("message", ""));

        ProcessedEvent.ProcessedEventId processedId = new ProcessedEvent.ProcessedEventId(envelope.eventId(), CONSUMER_GROUP);
        if (processedEventRepository.existsById(processedId)) {
            log.debug("Skipping duplicate NotificationRequested eventId={}", envelope.eventId());
            return;
        }

        String relatedEntityType = payload.get("relatedEntityType") == null ? null : String.valueOf(payload.get("relatedEntityType"));
        UUID relatedEntityId = null;
        Object rawRelated = payload.get("relatedEntityId");
        if (rawRelated != null && !"null".equalsIgnoreCase(String.valueOf(rawRelated))) {
            try {
                relatedEntityId = UUID.fromString(String.valueOf(rawRelated).trim());
            } catch (IllegalArgumentException exception) {
                log.warn("Malformed relatedEntityId={} eventId={}", rawRelated, envelope.eventId());
            }
        }

        String recipientEmail = payload.get("recipientEmail") == null ? null : String.valueOf(payload.get("recipientEmail"));
        String recipientMobile = payload.get("recipientMobile") == null ? null : String.valueOf(payload.get("recipientMobile"));
        Boolean critical = null;
        Object rawCritical = payload.get("critical");
        if (rawCritical != null) {
            critical = Boolean.valueOf(String.valueOf(rawCritical));
        }

        CreateNotificationRequest request = new CreateNotificationRequest(
                userId, type, title, message, relatedEntityType, relatedEntityId,
                recipientEmail, recipientMobile, critical);

        notificationService.createInternal(request);

        ProcessedEvent processed = new ProcessedEvent();
        processed.setEventId(envelope.eventId());
        processed.setConsumerGroup(CONSUMER_GROUP);
        processedEventRepository.save(processed);
            } finally {
            org.slf4j.MDC.remove("correlationId");
        }
}
}