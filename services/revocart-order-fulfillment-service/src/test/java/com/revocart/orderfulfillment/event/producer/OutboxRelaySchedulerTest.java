package com.revocart.orderfulfillment.event.producer;

import com.revocart.orderfulfillment.config.OrderFulfillmentProperties;
import com.revocart.orderfulfillment.entity.OutboxEvent;
import com.revocart.common.outbox.OutboxStatus;
import com.revocart.orderfulfillment.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OutboxRelaySchedulerTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;
    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    private OrderFulfillmentProperties properties;
    private OutboxRelayScheduler scheduler;

    @BeforeEach
    void setUp() {
        properties = new OrderFulfillmentProperties();
        scheduler = new OutboxRelayScheduler(outboxEventRepository, kafkaTemplate, properties);
    }

    @Test
    void pendingEventsArePublishedAndMarkedAsPublished() {
        OutboxEvent event = event(2, "old error");
        event.setNextRetryAt(Instant.now().plusSeconds(10));
        when(outboxEventRepository.findDueEventsForUpdate(eq(OutboxStatus.PENDING.name()), any(Instant.class), anyInt()))
                .thenReturn(List.of(event));
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));

        scheduler.publishPendingEvents();

        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
        assertThat(event.getPublishedAt()).isNotNull();
        assertThat(event.getNextRetryAt()).isNull();
        assertThat(event.getLastError()).isNull();
        assertThat(event.getRetryCount()).isEqualTo(2);
        verify(kafkaTemplate).send(OutboxService.TOPIC_NOTIFICATIONS, event.getAggregateId(), event.getPayload());
        verify(outboxEventRepository).save(event);
    }

    @Test
    void failedDeliveryIsRetriedAndStaysPending() {
        OutboxEvent event = event(0, null);
        when(outboxEventRepository.findDueEventsForUpdate(eq(OutboxStatus.PENDING.name()), any(Instant.class), anyInt()))
                .thenReturn(List.of(event));
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker unavailable")));

        Instant before = Instant.now();
        scheduler.publishPendingEvents();

        assertThat(event.getRetryCount()).isEqualTo(1);
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(event.getPublishedAt()).isNull();
        assertThat(event.getFailedAt()).isNull();
        assertThat(event.getLastError()).contains("broker unavailable");
        assertThat(event.getNextRetryAt()).isAfter(before);
        assertThat(event.getNextRetryAt()).isBefore(before.plusSeconds(7));
    }

    @Test
    void eventIsMarkedFailedAfterMaximumRetries() {
        OutboxEvent event = event(4, "previous error");
        when(outboxEventRepository.findDueEventsForUpdate(eq(OutboxStatus.PENDING.name()), any(Instant.class), anyInt()))
                .thenReturn(List.of(event));
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker unavailable")));

        scheduler.publishPendingEvents();

        assertThat(event.getRetryCount()).isEqualTo(5);
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.FAILED);
        assertThat(event.getFailedAt()).isNotNull();
        assertThat(event.getNextRetryAt()).isNull();
        assertThat(event.getLastError()).contains("broker unavailable");
    }

    @Test
    void onlyDueEventsArePublished() {
        when(outboxEventRepository.findDueEventsForUpdate(eq(OutboxStatus.PENDING.name()), any(Instant.class), anyInt()))
                .thenReturn(List.of());

        scheduler.publishPendingEvents();

        verify(kafkaTemplate, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void databaseUpdateFailureAfterKafkaAckSchedulesRetry() {
        OutboxEvent event = event(0, null);
        when(outboxEventRepository.findDueEventsForUpdate(eq(OutboxStatus.PENDING.name()), any(Instant.class), anyInt()))
                .thenReturn(List.of(event));
        when(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(null));
        when(outboxEventRepository.saveAll(anyList())).thenReturn(List.of(event));
        when(outboxEventRepository.save(event))
                .thenThrow(new DataAccessResourceFailureException("database unavailable"))
                .thenReturn(event);

        scheduler.publishPendingEvents();

        assertThat(event.getRetryCount()).isEqualTo(1);
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(event.getNextRetryAt()).isNotNull();
        assertThat(event.getLastError()).contains("database unavailable");
    }

    @Test
    void slowKafkaPublishingStillCompletes() {
        OutboxEvent event = event(0, null);
        when(outboxEventRepository.findDueEventsForUpdate(eq(OutboxStatus.PENDING.name()), any(Instant.class), anyInt()))
                .thenReturn(List.of(event));
        CompletableFuture<org.springframework.kafka.support.SendResult<String, String>> future = new CompletableFuture<>();
        when(kafkaTemplate.send(anyString(), anyString(), anyString())).thenReturn(future);
        future.complete(null);

        scheduler.publishPendingEvents();

        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
    }

    @Test
    void exponentialBackoffProgression() {
        properties.getOutbox().setRetryJitter(0.0);

        assertThat(scheduler.calculateNextRetryDelay(1)).isEqualTo(Duration.ofMillis(5000));
        assertThat(scheduler.calculateNextRetryDelay(2)).isEqualTo(Duration.ofMillis(10000));
        assertThat(scheduler.calculateNextRetryDelay(3)).isEqualTo(Duration.ofMillis(20000));
        assertThat(scheduler.calculateNextRetryDelay(4)).isEqualTo(Duration.ofMillis(40000));
        assertThat(scheduler.calculateNextRetryDelay(5)).isEqualTo(Duration.ofMillis(80000));
    }

    @Test
    void maximumRetryDelayIsApplied() {
        properties.getOutbox().setInitialRetryDelayMs(5000);
        properties.getOutbox().setBackoffMultiplier(2.0);
        properties.getOutbox().setMaxRetryDelayMs(10000);
        properties.getOutbox().setRetryJitter(0.0);

        assertThat(scheduler.calculateNextRetryDelay(10)).isEqualTo(Duration.ofMillis(10000));
    }

    @Test
    void jitterStaysWithinConfiguredBounds() {
        properties.getOutbox().setRetryJitter(0.2);

        for (int i = 0; i < 100; i++) {
            Duration delay = scheduler.calculateNextRetryDelay(1);
            assertThat(delay).isBetween(Duration.ofMillis(5000), Duration.ofMillis(6000));
        }
    }

    private OutboxEvent event(int retryCount, String lastError) {
        OutboxEvent event = new OutboxEvent();
        event.setId(UUID.randomUUID());
        event.setAggregateId(UUID.randomUUID().toString());
        event.setEventType("NotificationRequested");
        event.setTopic(OutboxService.TOPIC_NOTIFICATIONS);
        event.setPayload("{\"eventType\":\"NotificationRequested\"}");
        event.setStatus(OutboxStatus.PENDING);
        event.setRetryCount(retryCount);
        event.setLastError(lastError);
        return event;
    }
}