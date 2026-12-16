package com.revocart.identity.event.producer;

import com.revocart.identity.config.IdentityProperties;
import com.revocart.identity.entity.OutboxEvent;
import com.revocart.identity.entity.OutboxStatus;
import com.revocart.identity.repository.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DataJpaTest
@Testcontainers(disabledWithoutDocker = true)
class OutboxClaimingIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void skipLockedAllowsConcurrentClaims() throws Exception {
        new TransactionTemplate(transactionManager).execute(status -> {
            outboxEventRepository.deleteAll();
            return null;
        });
        OutboxEvent firstEvent = newEvent();
        OutboxEvent secondEvent = newEvent();
        new TransactionTemplate(transactionManager).execute(status -> {
            outboxEventRepository.save(firstEvent);
            outboxEventRepository.save(secondEvent);
            return null;
        });

        CountDownLatch firstClaimed = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        List<OutboxEvent> firstClaim = new ArrayList<>();

        Thread worker = new Thread(() -> new TransactionTemplate(transactionManager).execute(status -> {
            List<OutboxEvent> claimed = outboxEventRepository.findDueEventsForUpdate(
                    OutboxStatus.PENDING.name(), Instant.now(), 1);
            if (!claimed.isEmpty()) {
                claimed.get(0).setNextRetryAt(Instant.now().plusSeconds(60));
                outboxEventRepository.saveAll(claimed);
                outboxEventRepository.flush();
            }
            firstClaim.addAll(claimed);
            firstClaimed.countDown();
            try {
                releaseFirst.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            return null;
        }));
        worker.start();
        assertThat(firstClaimed.await(5, TimeUnit.SECONDS)).isTrue();

        Future<List<OutboxEvent>> secondClaimFuture = CompletableFuture.supplyAsync(() ->
                new TransactionTemplate(transactionManager).execute(status ->
                        outboxEventRepository.findDueEventsForUpdate(
                                OutboxStatus.PENDING.name(), Instant.now(), 10)), Executors.newSingleThreadExecutor());

        List<OutboxEvent> secondClaim = secondClaimFuture.get(2, TimeUnit.SECONDS);
        assertThat(secondClaim).hasSize(1);
        assertThat(secondClaim.get(0).getId()).isNotEqualTo(firstClaim.get(0).getId());

        releaseFirst.countDown();
        worker.join(5000);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentWorkersClaimDisjointEvents() throws Exception {
        new TransactionTemplate(transactionManager).execute(status -> {
            outboxEventRepository.deleteAll();
            return null;
        });
        List<OutboxEvent> events = new ArrayList<>();
        new TransactionTemplate(transactionManager).execute(status -> {
            for (int i = 0; i < 10; i++) {
                OutboxEvent event = newEvent();
                outboxEventRepository.save(event);
                events.add(event);
            }
            return null;
        });

        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        IdentityProperties properties = new IdentityProperties();
        OutboxRelayScheduler firstWorker = new OutboxRelayScheduler(
                outboxEventRepository, kafkaTemplate, properties, transactionManager);
        OutboxRelayScheduler secondWorker = new OutboxRelayScheduler(
                outboxEventRepository, kafkaTemplate, properties, transactionManager);

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        Future<?> first = executor.submit(() -> {
            start.await();
            firstWorker.publishPendingEvents();
            return null;
        });
        Future<?> second = executor.submit(() -> {
            start.await();
            secondWorker.publishPendingEvents();
            return null;
        });

        start.countDown();
        first.get(10, TimeUnit.SECONDS);
        second.get(10, TimeUnit.SECONDS);
        executor.shutdown();

        List<OutboxEvent> stored = outboxEventRepository.findAll();
        assertThat(stored).hasSize(10);
        assertThat(stored).allMatch(event -> event.getStatus() == OutboxStatus.PUBLISHED);
        verify(kafkaTemplate, times(10)).send(anyString(), anyString(), anyString());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void crashRecoveryAfterClaimLeaseExpiry() throws Exception {
        new TransactionTemplate(transactionManager).execute(status -> {
            outboxEventRepository.deleteAll();
            return null;
        });
        OutboxEvent event = newEvent();
        new TransactionTemplate(transactionManager).execute(status -> {
            outboxEventRepository.save(event);
            return null;
        });

        new TransactionTemplate(transactionManager).execute(status -> {
            List<OutboxEvent> claimed = outboxEventRepository.findDueEventsForUpdate(
                    OutboxStatus.PENDING.name(), Instant.now(), 10);
            claimed.get(0).setNextRetryAt(Instant.now().plusMillis(100));
            outboxEventRepository.saveAll(claimed);
            return null;
        });

        Thread.sleep(150);

        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        IdentityProperties properties = new IdentityProperties();
        OutboxRelayScheduler worker = new OutboxRelayScheduler(
                outboxEventRepository, kafkaTemplate, properties, transactionManager);
        worker.publishPendingEvents();

        OutboxEvent recovered = outboxEventRepository.findById(event.getId()).orElseThrow();
        assertThat(recovered.getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
    }

    private OutboxEvent newEvent() {
        OutboxEvent event = new OutboxEvent();
        event.setId(UUID.randomUUID());
        event.setAggregateId(UUID.randomUUID().toString());
        event.setEventType("UserAccountRegistered");
        event.setTopic(OutboxService.TOPIC_ACCOUNT_STATUS);
        event.setPayload("{\"eventType\":\"UserAccountRegistered\"}");
        event.setStatus(OutboxStatus.PENDING);
        return event;
    }
}
