package com.revocart.supportnotification.event.producer;

import com.revocart.common.event.EventEnvelope;
import com.revocart.common.outbox.OutboxStatus;
import com.revocart.supportnotification.config.CorrelationIdFilter;
import com.revocart.supportnotification.entity.OutboxEvent;
import com.revocart.supportnotification.repository.OutboxEventRepository;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class OutboxService {

    public static final String TOPIC_RETURNS = "revocart.returns.v1";
    public static final String PRODUCER_NAME = "revocart-support-notification-service";

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public OutboxService(OutboxEventRepository outboxEventRepository, ObjectMapper objectMapper) {
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    public void enqueue(String topic, String eventType, String aggregateId, Map<String, Object> payload) {
        UUID eventId = UUID.randomUUID();
        String correlationId = MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY);
        EventEnvelope envelope = new EventEnvelope(
                eventId,
                eventType,
                "1.0",
                Instant.now(),
                PRODUCER_NAME,
                correlationId,
                aggregateId,
                correlationId,
                payload
        );

        OutboxEvent outbox = new OutboxEvent();
        outbox.setId(eventId);
        outbox.setAggregateId(aggregateId == null ? "" : aggregateId);
        outbox.setEventType(eventType);
        outbox.setTopic(topic);
        outbox.setPayload(objectMapper.writeValueAsString(envelope));
        outbox.setStatus(OutboxStatus.PENDING);
        outboxEventRepository.save(outbox);
    }
}
