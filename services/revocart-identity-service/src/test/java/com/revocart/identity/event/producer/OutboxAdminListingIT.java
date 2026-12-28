package com.revocart.identity.event.producer;

import com.revocart.common.outbox.OutboxStatus;
import com.revocart.identity.entity.OutboxEvent;
import com.revocart.identity.exception.IdentityException;
import com.revocart.identity.repository.OutboxEventRepository;
import com.revocart.identity.repository.OutboxReplayAuditRepository;
import com.revocart.identity.service.OutboxAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Testcontainers(disabledWithoutDocker = true)
class OutboxAdminListingIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private OutboxReplayAuditRepository outboxReplayAuditRepository;

    private OutboxAdminService outboxAdminService;

    private OutboxEvent failedAlpha;
    private OutboxEvent failedBeta;
    private OutboxEvent failedGamma;

    @BeforeEach
    void setUp() {
        outboxAdminService = new OutboxAdminService(outboxEventRepository, outboxReplayAuditRepository);

        Instant base = Instant.parse("2026-12-20T10:00:00Z");
        failedAlpha = saveEvent(OutboxStatus.FAILED, "UserAccountStatusChanged",
                "revocart.identity.account.v1", "aggregate-alpha", base);
        failedBeta = saveEvent(OutboxStatus.FAILED, "StaffOffboarded",
                "revocart.workforce.staff.v1", "aggregate-beta", base.plusSeconds(3600));
        failedGamma = saveEvent(OutboxStatus.FAILED, "UserAccountStatusChanged",
                "revocart.workforce.staff.v1", "aggregate-gamma", base.plusSeconds(7200));

        saveEvent(OutboxStatus.PENDING, "UserAccountStatusChanged",
                "revocart.identity.account.v1", "aggregate-pending", base.plusSeconds(10800));
        saveEvent(OutboxStatus.PUBLISHED, "UserAccountStatusChanged",
                "revocart.identity.account.v1", "aggregate-published", base.plusSeconds(14400));
    }

    @Test
    void listsOnlyFailedEventsWithDefaultPagination() {
        Page<?> result = outboxAdminService.listFailedEvents(null, null, null, null, null,
                PageRequest.of(0, 20));

        assertThat(result.getTotalElements()).isEqualTo(3);
        assertThat(result.getContent()).hasSize(3);
        assertThat(result.getPageable().getPageNumber()).isZero();
        assertThat(result.getPageable().getPageSize()).isEqualTo(20);
    }

    @Test
    void paginatesFailedEvents() {
        Page<?> firstPage = outboxAdminService.listFailedEvents(null, null, null, null, null,
                PageRequest.of(0, 2, Sort.by(Sort.Direction.ASC, "failedAt")));
        Page<?> secondPage = outboxAdminService.listFailedEvents(null, null, null, null, null,
                PageRequest.of(1, 2, Sort.by(Sort.Direction.ASC, "failedAt")));

        assertThat(firstPage.getContent()).hasSize(2);
        assertThat(secondPage.getContent()).hasSize(1);
        assertThat(firstPage.getTotalElements()).isEqualTo(3);
    }

    @Test
    void returnsEmptyPageWhenNothingMatches() {
        Page<?> result = outboxAdminService.listFailedEvents("NoSuchEventType", null, null, null, null,
                PageRequest.of(0, 20));

        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isZero();
    }

    @Test
    void sortsByValidFieldAndDirection() {
        Page<?> descending = outboxAdminService.listFailedEvents(null, null, null, null, null,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "failedAt")));
        Page<?> ascending = outboxAdminService.listFailedEvents(null, null, null, null, null,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "failedAt")));

        List<UUID> descIds = descending.getContent().stream()
                .map(item -> ((com.revocart.identity.dto.response.OutboxEventSummaryResponse) item).eventId())
                .toList();
        List<UUID> ascIds = ascending.getContent().stream()
                .map(item -> ((com.revocart.identity.dto.response.OutboxEventSummaryResponse) item).eventId())
                .toList();

        assertThat(descIds).containsExactly(failedGamma.getId(), failedBeta.getId(), failedAlpha.getId());
        assertThat(ascIds).containsExactly(failedAlpha.getId(), failedBeta.getId(), failedGamma.getId());
    }

    @Test
    void filtersByEventType() {
        Page<?> result = outboxAdminService.listFailedEvents("StaffOffboarded", null, null, null, null,
                PageRequest.of(0, 20));

        assertThat(result.getTotalElements()).isEqualTo(1);
    }

    @Test
    void filtersByTopic() {
        Page<?> result = outboxAdminService.listFailedEvents(null, "revocart.workforce.staff.v1", null, null, null,
                PageRequest.of(0, 20));

        assertThat(result.getTotalElements()).isEqualTo(2);
    }

    @Test
    void filtersByAggregateId() {
        Page<?> result = outboxAdminService.listFailedEvents(null, null, "aggregate-alpha", null, null,
                PageRequest.of(0, 20));

        assertThat(result.getTotalElements()).isEqualTo(1);
    }

    @Test
    void filtersByFailedFrom() {
        Page<?> result = outboxAdminService.listFailedEvents(null, null, null,
                failedBeta.getFailedAt(), null, PageRequest.of(0, 20));

        assertThat(result.getTotalElements()).isEqualTo(2);
    }

    @Test
    void filtersByFailedTo() {
        Page<?> result = outboxAdminService.listFailedEvents(null, null, null, null,
                failedBeta.getFailedAt(), PageRequest.of(0, 20));

        assertThat(result.getTotalElements()).isEqualTo(2);
    }

    @Test
    void combinesAllFilters() {
        Page<?> result = outboxAdminService.listFailedEvents("UserAccountStatusChanged",
                "revocart.workforce.staff.v1", "aggregate-gamma",
                failedGamma.getFailedAt().minusSeconds(60), failedGamma.getFailedAt().plusSeconds(60),
                PageRequest.of(0, 20));

        assertThat(result.getTotalElements()).isEqualTo(1);
        var summary = (com.revocart.identity.dto.response.OutboxEventSummaryResponse) result.getContent().get(0);
        assertThat(summary.eventId()).isEqualTo(failedGamma.getId());
    }

    @Test
    void rejectsDateRangeWhereFailedFromIsAfterFailedTo() {
        Instant from = Instant.parse("2026-12-25T00:00:00Z");
        Instant to = Instant.parse("2026-12-24T00:00:00Z");

        assertThatThrownBy(() -> outboxAdminService.listFailedEvents(null, null, null, from, to,
                PageRequest.of(0, 20)))
                .isInstanceOfSatisfying(IdentityException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("VALIDATION_FAILED");
                });
    }

    private OutboxEvent saveEvent(OutboxStatus status, String eventType, String topic,
                                  String aggregateId, Instant failedAt) {
        OutboxEvent event = new OutboxEvent();
        event.setId(UUID.randomUUID());
        event.setAggregateId(aggregateId);
        event.setEventType(eventType);
        event.setTopic(topic);
        event.setPayload("{\"eventType\":\"" + eventType + "\"}");
        event.setStatus(status);
        event.setRetryCount(5);
        event.setFailedAt(status == OutboxStatus.FAILED ? failedAt : null);
        event.setLastError(status == OutboxStatus.FAILED ? "broker unavailable" : null);
        return outboxEventRepository.save(event);
    }
}
