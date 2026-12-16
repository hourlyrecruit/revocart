package com.revocart.identity.event.producer;

import com.revocart.identity.dto.request.OutboxReplayRequest;
import com.revocart.identity.entity.OutboxEvent;
import com.revocart.identity.entity.OutboxReplayAudit;
import com.revocart.identity.entity.OutboxStatus;
import com.revocart.identity.repository.OutboxEventRepository;
import com.revocart.identity.repository.OutboxReplayAuditRepository;
import com.revocart.identity.service.OutboxAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.ConfluentKafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = "eureka.client.enabled=false")
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
class OutboxReplayIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Container
    @ServiceConnection
    static ConfluentKafkaContainer kafka = new ConfluentKafkaContainer(
            org.testcontainers.utility.DockerImageName.parse("confluentinc/cp-kafka:7.7.1"))
            .withStartupTimeout(java.time.Duration.ofMinutes(2));

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private OutboxReplayAuditRepository outboxReplayAuditRepository;

    @Autowired
    private OutboxAdminService outboxAdminService;

    @Autowired
    private OutboxRelayScheduler outboxRelayScheduler;

    @BeforeEach
    void clean() {
        outboxReplayAuditRepository.deleteAll();
        outboxEventRepository.deleteAll();
    }

    @Test
    void replayFailedEventPreservesIdentityAndResetsRetryState() {
        OutboxEvent failed = failedEvent();
        outboxEventRepository.save(failed);

        var response = outboxAdminService.replayFailedEvent(
                failed.getId(), UUID.randomUUID(), new OutboxReplayRequest("manual replay"));

        assertThat(response.eventId()).isEqualTo(failed.getId());
        assertThat(response.previousStatus()).isEqualTo("FAILED");
        assertThat(response.newStatus()).isEqualTo("PENDING");

        OutboxEvent replayed = outboxEventRepository.findById(failed.getId()).orElseThrow();
        assertThat(replayed.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(replayed.getRetryCount()).isZero();
        assertThat(replayed.getNextRetryAt()).isNull();
        assertThat(replayed.getLastError()).isNull();
        assertThat(replayed.getPayload()).isEqualTo(failed.getPayload());

        List<OutboxReplayAudit> audits = outboxReplayAuditRepository.findAll();
        assertThat(audits).hasSize(1);
        assertThat(audits.get(0).getOutboxEventId()).isEqualTo(failed.getId());
        assertThat(audits.get(0).getOutcome()).isEqualTo("SUCCESS");
    }

    @Test
    void replayRejectsPendingAndPublishedEvents() {
        OutboxEvent pending = failedEvent();
        pending.setStatus(OutboxStatus.PENDING);
        pending.setFailedAt(null);
        outboxEventRepository.save(pending);

        assertThatThrownBy(() -> outboxAdminService.replayFailedEvent(
                pending.getId(), UUID.randomUUID(), null))
                .hasMessageContaining("Only FAILED");

        OutboxEvent published = failedEvent();
        published.setStatus(OutboxStatus.PUBLISHED);
        published.setFailedAt(null);
        outboxEventRepository.save(published);

        assertThatThrownBy(() -> outboxAdminService.replayFailedEvent(
                published.getId(), UUID.randomUUID(), null))
                .hasMessageContaining("Only FAILED");
    }

    @Test
    void replayRejectsUnknownEvent() {
        assertThatThrownBy(() -> outboxAdminService.replayFailedEvent(
                UUID.randomUUID(), UUID.randomUUID(), null))
                .hasMessageContaining("was not found");
    }

    @Test
    void replayedEventCanBePublished() {
        OutboxEvent failed = failedEvent();
        outboxEventRepository.save(failed);

        outboxAdminService.replayFailedEvent(failed.getId(), UUID.randomUUID(), null);
        outboxRelayScheduler.publishPendingEvents();

        OutboxEvent published = outboxEventRepository.findById(failed.getId()).orElseThrow();
        assertThat(published.getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
        assertThat(published.getPublishedAt()).isNotNull();
    }

    @Test
    void concurrentReplayRequestsProduceOneSuccessAndOneConflict() throws Exception {
        OutboxEvent failed = failedEvent();
        outboxEventRepository.save(failed);

        UUID actor = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        Future<?> first = executor.submit(() -> {
            start.await();
            try {
                outboxAdminService.replayFailedEvent(failed.getId(), actor, null);
            } catch (Exception ignored) {
            }
            return null;
        });
        Future<?> second = executor.submit(() -> {
            start.await();
            try {
                outboxAdminService.replayFailedEvent(failed.getId(), actor, null);
            } catch (Exception ignored) {
            }
            return null;
        });

        start.countDown();
        first.get(10, TimeUnit.SECONDS);
        second.get(10, TimeUnit.SECONDS);
        executor.shutdown();

        OutboxEvent replayed = outboxEventRepository.findById(failed.getId()).orElseThrow();
        assertThat(replayed.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(outboxReplayAuditRepository.findAll()).hasSize(1);
    }

    @Test
    void replayCannotResetEventClaimedByRelay() {
        OutboxEvent event = failedEvent();
        event.setStatus(OutboxStatus.PENDING);
        event.setFailedAt(null);
        event.setNextRetryAt(Instant.now().plusSeconds(60));
        outboxEventRepository.save(event);

        assertThatThrownBy(() -> outboxAdminService.replayFailedEvent(
                event.getId(), UUID.randomUUID(), null))
                .hasMessageContaining("Only FAILED");
    }

    private OutboxEvent failedEvent() {
        OutboxEvent event = new OutboxEvent();
        event.setId(UUID.randomUUID());
        event.setAggregateId(UUID.randomUUID().toString());
        event.setEventType("UserAccountStatusChanged");
        event.setTopic(OutboxService.TOPIC_ACCOUNT_STATUS);
        event.setPayload("{\"eventType\":\"UserAccountStatusChanged\"}");
        event.setStatus(OutboxStatus.FAILED);
        event.setRetryCount(5);
        event.setFailedAt(Instant.now());
        event.setLastError("broker unavailable");
        return event;
    }
}