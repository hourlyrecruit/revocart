package com.revocart.supportnotification.event.consumer;

import com.revocart.common.event.EventEnvelope;
import com.revocart.supportnotification.entity.ProcessedEvent;
import com.revocart.supportnotification.repository.ProcessedEventRepository;
import com.revocart.supportnotification.service.ReturnsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

@Component
public class PaymentRefundEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(PaymentRefundEventConsumer.class);
    private static final String CONSUMER_GROUP = "revocart-support-notification-service";

    private final ObjectMapper objectMapper;
    private final ProcessedEventRepository processedEventRepository;
    private final ReturnsService returnsService;

    public PaymentRefundEventConsumer(ObjectMapper objectMapper,
                                      ProcessedEventRepository processedEventRepository,
                                      ReturnsService returnsService) {
        this.objectMapper = objectMapper;
        this.processedEventRepository = processedEventRepository;
        this.returnsService = returnsService;
    }

    @KafkaListener(
            topics = "${revocart.supportnotification.topics.payments:revocart.payments.v1}",
            groupId = "${spring.application.name}",
            autoStartup = "${revocart.supportnotification.kafka.consumer-enabled:true}"
    )
    @Transactional
    public void onPaymentEvent(String rawMessage) {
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
            if (!"RefundCompleted".equals(envelope.eventType())) {
                return;
            }
            Map<String, Object> payload = envelope.payload();
            Object rawRefundId = payload == null ? null : payload.get("refundId");
            if (rawRefundId == null) {
                rawRefundId = envelope.aggregateId();
            }
            if (rawRefundId == null) {
                throw new IllegalArgumentException("RefundCompleted event is missing refundId");
            }
            UUID refundId;
            try {
                refundId = UUID.fromString(String.valueOf(rawRefundId).trim());
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException("RefundCompleted event has malformed refundId: " + rawRefundId, exception);
            }

            ProcessedEvent.ProcessedEventId processedId = new ProcessedEvent.ProcessedEventId(envelope.eventId(), CONSUMER_GROUP);
            if (processedEventRepository.existsById(processedId)) {
                log.debug("Skipping duplicate RefundCompleted eventId={}", envelope.eventId());
                return;
            }

            boolean applied = returnsService.applyPaymentRefundCompleted(refundId);
            if (!applied) {
                log.debug("No return found for refundId={} eventId={}", refundId, envelope.eventId());
                return;
            }

            ProcessedEvent processed = new ProcessedEvent();
            processed.setEventId(envelope.eventId());
            processed.setConsumerGroup(CONSUMER_GROUP);
            processedEventRepository.save(processed);
            log.info("Applied RefundCompleted for refundId={} eventId={}", refundId, envelope.eventId());
        } finally {
            org.slf4j.MDC.remove("correlationId");
        }
    }
}
