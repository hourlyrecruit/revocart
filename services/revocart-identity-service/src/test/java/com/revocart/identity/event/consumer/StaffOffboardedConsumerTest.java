package com.revocart.identity.event.consumer;

import com.revocart.identity.entity.AccountStatus;
import com.revocart.identity.entity.ProcessedEvent;
import com.revocart.identity.entity.UserAccount;
import com.revocart.identity.event.producer.OutboxService;
import com.revocart.identity.repository.IdentityAuditLogRepository;
import com.revocart.identity.repository.ProcessedEventRepository;
import com.revocart.identity.repository.RefreshSessionRepository;
import com.revocart.identity.repository.UserAccountRepository;
import com.revocart.identity.repository.UserPermissionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StaffOffboardedConsumerTest {

    @Mock
    private ProcessedEventRepository processedEventRepository;
    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private UserPermissionRepository userPermissionRepository;
    @Mock
    private RefreshSessionRepository refreshSessionRepository;
    @Mock
    private IdentityAuditLogRepository auditLogRepository;
    @Mock
    private OutboxService outboxService;
    @Mock
    private com.revocart.identity.service.PermissionGroupService permissionGroupService;

    private StaffOffboardedConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new StaffOffboardedConsumer(
                new ObjectMapper(),
                processedEventRepository,
                userAccountRepository,
                userPermissionRepository,
                refreshSessionRepository,
                auditLogRepository,
                outboxService,
                null,
                permissionGroupService
        );
    }

    @Test
    void offboardedStaffIsDeactivatedAndPermissionsRevoked() {
        UUID userId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        UserAccount staff = staffUser(userId);
        when(processedEventRepository.existsById(any(ProcessedEvent.ProcessedEventId.class))).thenReturn(false);
        when(userAccountRepository.findById(userId)).thenReturn(Optional.of(staff));

        consumer.onStaffEvent(message(eventId, "StaffOffboarded", userId));

        assertThat(staff.getAccountStatus()).isEqualTo(AccountStatus.DEACTIVATED);
        assertThat(staff.getTokenVersion()).isEqualTo(1);
        verify(userPermissionRepository).deleteByUserId(userId);
        verify(permissionGroupService).invalidateEffectivePermissions(userId);
        verify(refreshSessionRepository).revokeAllForUser(eq(userId), any(Instant.class));
        verify(auditLogRepository).save(any());
        verify(outboxService).enqueue(eq(OutboxService.TOPIC_ACCOUNT_STATUS), eq("UserAccountStatusChanged"),
                eq(userId.toString()), anyMap());

        ArgumentCaptor<ProcessedEvent> processedCaptor = ArgumentCaptor.forClass(ProcessedEvent.class);
        verify(processedEventRepository).save(processedCaptor.capture());
        assertThat(processedCaptor.getValue().getEventId()).isEqualTo(eventId);
        assertThat(processedCaptor.getValue().getConsumerGroup()).isEqualTo("revocart-identity-service");
    }

    @Test
    void duplicateEventIsIgnored() {
        when(processedEventRepository.existsById(any(ProcessedEvent.ProcessedEventId.class))).thenReturn(true);

        consumer.onStaffEvent(message(UUID.randomUUID(), "StaffOffboarded", UUID.randomUUID()));

        verify(userAccountRepository, never()).findById(any());
        verify(userAccountRepository, never()).save(any());
        verify(processedEventRepository, never()).save(any());
        verify(refreshSessionRepository, never()).revokeAllForUser(any(), any());
    }

    @Test
    void unsupportedEventTypeIsRejected() {
        assertThatThrownBy(() -> consumer.onStaffEvent(message(UUID.randomUUID(), "StaffHired", UUID.randomUUID())))
                .isInstanceOf(IllegalArgumentException.class);

        verify(userAccountRepository, never()).findById(any());
        verify(processedEventRepository, never()).save(any());
    }

    @Test
    void missingUserIdIsRejected() {
        UUID eventId = UUID.randomUUID();
        String json = message(eventId, "StaffOffboarded", null);

        assertThatThrownBy(() -> consumer.onStaffEvent(json))
                .isInstanceOf(IllegalArgumentException.class);

        verify(userAccountRepository, never()).findById(any());
        verify(processedEventRepository, never()).save(any());
    }

    @Test
    void malformedUserIdIsRejected() {
        UUID eventId = UUID.randomUUID();
        String json = message(eventId, "StaffOffboarded", "not-a-uuid");

        assertThatThrownBy(() -> consumer.onStaffEvent(json))
                .isInstanceOf(IllegalArgumentException.class);

        verify(userAccountRepository, never()).findById(any());
        verify(processedEventRepository, never()).save(any());
    }

    private UserAccount staffUser(UUID userId) {
        UserAccount user = new UserAccount();
        user.setId(userId);
        user.setFullName("Staff One");
        user.setEmail("staff@example.com");
        user.setPasswordHash("stored-hash");
        user.setAccountStatus(AccountStatus.ACTIVE);
        user.setInternalStaff(true);
        return user;
    }

    private String message(UUID eventId, String eventType, Object userId) {
        String payload = userId == null ? "" : "\"userId\": \"" + userId + "\"";
        return """
                {
                  "eventId": "%s",
                  "eventType": "%s",
                  "eventVersion": "1.0",
                  "producer": "revocart-operations-service",
                  "correlationId": "corr-123",
                  "aggregateId": "%s",
                  "payload": { %s }
                }
                """.formatted(eventId, eventType, eventId, payload);
    }
}
