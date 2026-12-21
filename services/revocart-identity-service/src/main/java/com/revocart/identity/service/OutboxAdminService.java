package com.revocart.identity.service;

import com.revocart.identity.config.CorrelationIdFilter;
import com.revocart.identity.dto.request.OutboxReplayRequest;
import com.revocart.identity.dto.response.OutboxEventDetailResponse;
import com.revocart.identity.dto.response.OutboxEventSummaryResponse;
import com.revocart.identity.dto.response.OutboxReplayResponse;
import com.revocart.identity.entity.OutboxEvent;
import com.revocart.identity.entity.OutboxReplayAudit;
import com.revocart.common.outbox.OutboxStatus;
import com.revocart.identity.exception.IdentityException;
import com.revocart.identity.repository.OutboxEventRepository;
import com.revocart.identity.repository.OutboxReplayAuditRepository;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class OutboxAdminService {

    private final OutboxEventRepository outboxEventRepository;
    private final OutboxReplayAuditRepository outboxReplayAuditRepository;

    public OutboxAdminService(OutboxEventRepository outboxEventRepository,
                              OutboxReplayAuditRepository outboxReplayAuditRepository) {
        this.outboxEventRepository = outboxEventRepository;
        this.outboxReplayAuditRepository = outboxReplayAuditRepository;
    }

    public Page<OutboxEventSummaryResponse> listFailedEvents(String eventType,
                                                            String topic,
                                                            String aggregateId,
                                                            Instant failedFrom,
                                                            Instant failedTo,
                                                            Pageable pageable) {
        Specification<OutboxEvent> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("status"), OutboxStatus.FAILED));
            if (eventType != null && !eventType.isBlank()) {
                predicates.add(cb.equal(root.get("eventType"), eventType));
            }
            if (topic != null && !topic.isBlank()) {
                predicates.add(cb.equal(root.get("topic"), topic));
            }
            if (aggregateId != null && !aggregateId.isBlank()) {
                predicates.add(cb.equal(root.get("aggregateId"), aggregateId));
            }
            if (failedFrom != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("failedAt"), failedFrom));
            }
            if (failedTo != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("failedAt"), failedTo));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return outboxEventRepository.findAll(spec, pageable).map(this::toSummary);
    }

    public OutboxEventDetailResponse getFailedEvent(UUID eventId) {
        OutboxEvent event = outboxEventRepository.findById(eventId)
                .orElseThrow(() -> new IdentityException(HttpStatus.NOT_FOUND, "OUTBOX_EVENT_NOT_FOUND",
                        "Outbox event was not found."));
        return toDetail(event);
    }

    @Transactional
    public OutboxReplayResponse replayFailedEvent(UUID eventId, UUID actorId, OutboxReplayRequest request) {
        OutboxEvent event = outboxEventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new IdentityException(HttpStatus.NOT_FOUND, "OUTBOX_EVENT_NOT_FOUND",
                        "Outbox event was not found."));

        if (event.getStatus() != OutboxStatus.FAILED) {
            throw new IdentityException(HttpStatus.CONFLICT, "OUTBOX_EVENT_NOT_REPLAYABLE",
                    "Only FAILED outbox events can be replayed.");
        }

        String previousStatus = event.getStatus().name();
        event.setStatus(OutboxStatus.PENDING);
        event.setRetryCount(0);
        event.setNextRetryAt(null);
        event.setLastError(null);
        event.setPublishedAt(null);
        outboxEventRepository.save(event);

        OutboxReplayAudit audit = new OutboxReplayAudit();
        audit.setOutboxEventId(eventId);
        audit.setActorId(actorId);
        audit.setPreviousStatus(previousStatus);
        audit.setNewStatus(OutboxStatus.PENDING.name());
        audit.setOutcome("SUCCESS");
        audit.setReason(request == null ? null : request.reason());
        audit.setCorrelationId(MDC.get(CorrelationIdFilter.CORRELATION_ID_MDC_KEY));
        outboxReplayAuditRepository.save(audit);

        return new OutboxReplayResponse(eventId, previousStatus, OutboxStatus.PENDING.name(),
                "SUCCESS", audit.getReplayedAt());
    }

    private OutboxEventSummaryResponse toSummary(OutboxEvent event) {
        return new OutboxEventSummaryResponse(
                event.getId(),
                event.getAggregateId(),
                event.getEventType(),
                event.getTopic(),
                event.getRetryCount(),
                event.getCreatedAt(),
                event.getFailedAt(),
                event.getLastError()
        );
    }

    private OutboxEventDetailResponse toDetail(OutboxEvent event) {
        return new OutboxEventDetailResponse(
                event.getId(),
                event.getAggregateId(),
                event.getEventType(),
                event.getTopic(),
                event.getPayload(),
                event.getStatus().name(),
                event.getRetryCount(),
                event.getCreatedAt(),
                event.getFailedAt(),
                event.getPublishedAt(),
                event.getNextRetryAt(),
                event.getLastError()
        );
    }
}