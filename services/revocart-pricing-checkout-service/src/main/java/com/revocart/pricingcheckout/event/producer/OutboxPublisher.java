package com.revocart.pricingcheckout.event.producer;

import com.revocart.pricingcheckout.entity.OutboxEvent;
import com.revocart.pricingcheckout.repository.OutboxEventRepository;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class OutboxPublisher {
    private final OutboxEventRepository events;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper objectMapper;

    public OutboxPublisher(OutboxEventRepository events, KafkaTemplate<String, String> kafka,
                           ObjectMapper objectMapper) {
        this.events = events; this.kafka = kafka; this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelayString = "${revocart.outbox.poll-interval-ms:1000}")
    @Transactional
    public void publishBatch() {
        for (OutboxEvent event : events.findNextBatch()) {
            try {
                Map<String, Object> envelope = new LinkedHashMap<>();
                envelope.put("eventId", event.getId());
                envelope.put("eventType", event.getEventType());
                envelope.put("eventVersion", "1.0");
                envelope.put("occurredAt", Instant.now());
                envelope.put("producer", "revocart-pricing-checkout-service");
                envelope.put("aggregateId", event.getAggregateId());
                envelope.put("payload", objectMapper.readTree(event.getPayload()));
                String json = objectMapper.writeValueAsString(envelope);
                kafka.send(event.getTopic(), event.getAggregateId().toString(), json).get(5, java.util.concurrent.TimeUnit.SECONDS);
                event.published();
            } catch (Exception ex) {
                break;
            }
        }
    }
}
