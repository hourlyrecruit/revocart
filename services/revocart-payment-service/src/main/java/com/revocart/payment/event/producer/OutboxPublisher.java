package com.revocart.payment.event.producer;
import com.revocart.payment.entity.OutboxEvent; import com.revocart.payment.repository.OutboxEventRepository; import org.slf4j.Logger; import org.slf4j.LoggerFactory; import org.springframework.kafka.core.KafkaTemplate; import org.springframework.scheduling.annotation.Scheduled; import org.springframework.stereotype.Component; import java.util.concurrent.TimeUnit;
@Component
public class OutboxPublisher {
 private static final Logger log=LoggerFactory.getLogger(OutboxPublisher.class); private final OutboxEventRepository repository; private final KafkaTemplate<String,String> kafka;
 public OutboxPublisher(OutboxEventRepository repository,KafkaTemplate<String,String> kafka){this.repository=repository;this.kafka=kafka;}
 @Scheduled(fixedDelayString="${revocart.payment.outbox-poll-ms:1000}")
 public void publish(){for(OutboxEvent event:repository.findTop100ByPublishedAtIsNullOrderByCreatedAtAsc())publishOne(event);}
 public void publishOne(OutboxEvent event){try{kafka.send(event.getTopic(),event.getAggregateId(),event.getPayload()).get(5,TimeUnit.SECONDS);event.markPublished();repository.save(event);}catch(Exception ex){event.incrementAttempts();repository.save(event);log.warn("Outbox publish failed for event {} (attempt {})",event.getId(),event.getAttempts());}}
}
