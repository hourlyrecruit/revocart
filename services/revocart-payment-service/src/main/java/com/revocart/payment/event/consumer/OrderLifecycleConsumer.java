package com.revocart.payment.event.consumer;
import com.revocart.payment.service.PaymentApplicationService; import org.springframework.kafka.annotation.KafkaListener; import org.springframework.stereotype.Component; import tools.jackson.databind.JsonNode; import tools.jackson.databind.ObjectMapper;
@Component
public class OrderLifecycleConsumer {
 private final PaymentApplicationService service; private final ObjectMapper mapper;
 public OrderLifecycleConsumer(PaymentApplicationService service,ObjectMapper mapper){this.service=service;this.mapper=mapper;}
 @KafkaListener(topics="${revocart.payment.kafka.order-lifecycle-topic:revocart.orders.lifecycle.v1}",groupId="${spring.kafka.consumer.group-id:revocart-payment-service}")
 public void consume(String message){try{JsonNode root=mapper.readTree(message);String eventId=root.path("eventId").asString();String eventType=root.path("eventType").asString();service.handleOrderLifecycleEvent(eventId,eventType,root.path("payload"));}catch(Exception ex){throw new IllegalStateException("Unable to process order lifecycle event",ex);}}
}
