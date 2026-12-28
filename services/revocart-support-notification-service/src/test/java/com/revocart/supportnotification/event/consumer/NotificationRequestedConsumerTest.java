package com.revocart.supportnotification.event.consumer;

import com.revocart.supportnotification.entity.ProcessedEvent;
import com.revocart.common.event.EventEnvelope;
import com.revocart.supportnotification.repository.ProcessedEventRepository;
import com.revocart.supportnotification.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationRequestedConsumerTest {

    @Mock
    private ProcessedEventRepository processedEventRepository;
    @Mock
    private NotificationService notificationService;

    private ObjectMapper objectMapper;
    private NotificationRequestedConsumer consumer;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        consumer = new NotificationRequestedConsumer(objectMapper, processedEventRepository, notificationService);
    }

    @Test
    void consumesValidEventAndWritesNotification() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID relatedId = UUID.randomUUID();
        EventEnvelope envelope = new EventEnvelope(
                eventId, "NotificationRequested", "1.0", java.time.Instant.now(),
                "revocart-order-fulfillment-service", "corr-1", userId.toString(), "corr-1",
                Map.of(
                        "userId", userId.toString(),
                        "type", "ORDER_CANCELLED",
                        "title", "Order updated",
                        "message", "Your order is now CANCELLED.",
                        "relatedEntityType", "ORDER",
                        "relatedEntityId", relatedId.toString(),
                        "recipientEmail", "buyer@example.com",
                        "critical", false
                )
        );
        String raw = objectMapper.writeValueAsString(envelope);

        when(processedEventRepository.existsById(any(ProcessedEvent.ProcessedEventId.class))).thenReturn(false);

        consumer.onNotificationEvent(raw);

        verify(notificationService).createInternal(any());
        ArgumentCaptor<ProcessedEvent> captor = ArgumentCaptor.forClass(ProcessedEvent.class);
        verify(processedEventRepository).save(captor.capture());
        assertThat(captor.getValue().getEventId()).isEqualTo(eventId);
    }

    @Test
    void skipsDuplicateEvent() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        EventEnvelope envelope = new EventEnvelope(
                eventId, "NotificationRequested", "1.0", java.time.Instant.now(),
                "p", null, userId.toString(), null,
                Map.of("userId", userId.toString(), "type", "T", "title", "t", "message", "m")
        );
        String raw = objectMapper.writeValueAsString(envelope);

        when(processedEventRepository.existsById(any(ProcessedEvent.ProcessedEventId.class))).thenReturn(true);

        consumer.onNotificationEvent(raw);

        verify(notificationService, never()).createInternal(any());
        verify(processedEventRepository, never()).save(any());
    }

    @Test
    void throwsOnInvalidJson() {
        assertThatThrownBy(() -> consumer.onNotificationEvent("not-json"))
                .isInstanceOf(tools.jackson.core.JacksonException.class);
    }

    @Test
    void clearsCorrelationIdFromMdcAfterProcessing() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        EventEnvelope envelope = new EventEnvelope(
                eventId, "NotificationRequested", "1.0", java.time.Instant.now(),
                "p", "corr-1", userId.toString(), "corr-1",
                Map.of("userId", userId.toString(), "type", "T", "title", "t", "message", "m")
        );
        String raw = objectMapper.writeValueAsString(envelope);

        when(processedEventRepository.existsById(any(ProcessedEvent.ProcessedEventId.class))).thenReturn(true);
        MDC.put("correlationId", "incoming");

        consumer.onNotificationEvent(raw);

        assertThat(MDC.get("correlationId")).isNull();
    }

    @Test
    void throwsOnUnsupportedEventType() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        EventEnvelope envelope = new EventEnvelope(
                eventId, "OtherType", "1.0", java.time.Instant.now(),
                "p", null, userId.toString(), null,
                Map.of("userId", userId.toString(), "type", "T", "title", "t", "message", "m")
        );
        String raw = objectMapper.writeValueAsString(envelope);

        assertThatThrownBy(() -> consumer.onNotificationEvent(raw))
                .isInstanceOf(IllegalArgumentException.class);
    }
}