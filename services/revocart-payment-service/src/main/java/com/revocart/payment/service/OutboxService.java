package com.revocart.payment.service;
import com.revocart.payment.entity.OutboxEvent; import com.revocart.payment.repository.OutboxEventRepository; import org.springframework.stereotype.Service; import tools.jackson.databind.ObjectMapper; import java.time.Instant; import java.util.*;
@Service
public class OutboxService {
 private final OutboxEventRepository repository; private final ObjectMapper mapper;
 public OutboxService(OutboxEventRepository repository,ObjectMapper mapper){this.repository=repository;this.mapper=mapper;}
 public void add(String eventType,String topic,String aggregateId,Map<String,Object> payload){
  try {String correlation=org.slf4j.MDC.get("correlationId"); Map<String,Object> envelope=new LinkedHashMap<>(); envelope.put("eventId",UUID.randomUUID().toString()); envelope.put("eventType",eventType); envelope.put("eventVersion","1.0"); envelope.put("occurredAt",Instant.now().toString()); envelope.put("producer","revocart-payment-service"); envelope.put("correlationId",correlation); envelope.put("aggregateId",aggregateId); envelope.put("traceId",null); envelope.put("payload",payload); repository.save(new OutboxEvent(eventType,topic,aggregateId,mapper.writeValueAsString(envelope)));}
  catch(Exception ex){throw new IllegalStateException("Unable to serialize payment outbox event",ex);}
 }
}
