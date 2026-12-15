package com.revocart.orderfulfillment.event.consumer;
import com.revocart.orderfulfillment.service.OrderFulfillmentService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

@Component
public class PaymentEventConsumer {
    private final OrderFulfillmentService service;
    private final ObjectMapper mapper;
    public PaymentEventConsumer(OrderFulfillmentService service,ObjectMapper mapper){this.service=service;this.mapper=mapper;}

    @KafkaListener(topics="${revocart.kafka.payment-topic:revocart.payment.status.v1,revocart.payment.settlement.v1}")
    public void consume(String payload){
        try{
            JsonNode node=mapper.readTree(payload);
            String type=first(node,"eventType","type");
            String eventId=first(node,"eventId","id");
            if(!"PaymentCaptured".equals(type)&&!"PaymentFailed".equals(type)&&!"RefundCompleted".equals(type))return;
            JsonNode body=node.path("payload");
            String order=first(body,"orderId");
            if(order==null)order=first(node,"orderId","aggregateId");
            if(eventId==null||order==null)throw new IllegalArgumentException("Payment event is missing its event or order identifier.");
            UUID orderId=UUID.fromString(order);
            if("PaymentCaptured".equals(type))service.paymentCaptured(eventId,orderId);
            else if("PaymentFailed".equals(type))service.paymentFailed(eventId,orderId);
            else if("RefundCompleted".equals(type))service.refundCompleted(eventId,orderId);
        }catch(RuntimeException ex){
            throw ex;
        }catch(Exception ex){
            throw new IllegalArgumentException("Invalid payment event envelope.",ex);
        }
    }
    private String first(JsonNode node,String... names){
        for(String n:names)if(node.has(n)&&!node.get(n).isNull())return node.get(n).asText();
        return null;
    }
}
