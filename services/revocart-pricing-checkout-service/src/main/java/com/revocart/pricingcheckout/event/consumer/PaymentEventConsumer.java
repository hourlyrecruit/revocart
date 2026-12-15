package com.revocart.pricingcheckout.event.consumer;

import com.revocart.pricingcheckout.service.CheckoutStateService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

@Component
public class PaymentEventConsumer {
    private final ObjectMapper objectMapper;
    private final CheckoutStateService checkoutState;

    public PaymentEventConsumer(ObjectMapper objectMapper, CheckoutStateService checkoutState) {
        this.objectMapper = objectMapper; this.checkoutState = checkoutState;
    }

    @KafkaListener(topics = "${revocart.messaging.payment-topic:revocart.payment.status.v1}",
            groupId = "${spring.kafka.consumer.group-id}")
    public void consume(String message) {
        try {
            var event = objectMapper.readTree(message);
            String type = event.path("eventType").asText("");
            if (!"PaymentCaptured".equals(type) && !"PaymentFailed".equals(type)) return;
            UUID eventId = UUID.fromString(event.path("eventId").asText());
            UUID orderId = UUID.fromString(event.path("payload").path("orderId").asText());
            checkoutState.consumePaymentEvent(eventId, orderId, "PaymentCaptured".equals(type));
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid payment event envelope.", ex);
        }
    }
}
