package com.revocart.orderfulfillment.event.producer;
import com.revocart.orderfulfillment.entity.OutboxEvent;
import com.revocart.orderfulfillment.repository.OutboxEventRepository;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class OutboxPublisher {
    private final OutboxEventRepository repository;
    private final KafkaTemplate<String,String> kafka;
    private final ObjectMapper mapper;
    public OutboxPublisher(OutboxEventRepository repository,KafkaTemplate<String,String> kafka,ObjectMapper mapper){
        this.repository=repository;this.kafka=kafka;this.mapper=mapper;
    }

    @Scheduled(fixedDelayString="${revocart.outbox.publish-delay-ms:5000}")
    @Transactional
    public void publishPending(){
        for(OutboxEvent event:repository.findNextBatch()){
            try{
                JsonNode payload=mapper.readTree(event.getPayload());
                Map<String,Object> envelope=new LinkedHashMap<>();
                envelope.put("eventId",event.getId());
                envelope.put("eventType",event.getEventType());
                envelope.put("eventVersion","1.0");
                envelope.put("occurredAt",Instant.now());
                envelope.put("producer","revocart-order-fulfillment-service");
                envelope.put("aggregateId",event.getAggregateId());
                envelope.put("payload",payload);
                kafka.send(event.getTopic(),event.getAggregateId().toString(),mapper.writeValueAsString(envelope)).get();
                event.setStatus("PUBLISHED");event.setPublishedAt(Instant.now());event.setAttempts(event.getAttempts()+1);repository.save(event);
            }catch(Exception e){
                event.setAttempts(event.getAttempts()+1);repository.save(event);
                break;
            }
        }
    }
}
