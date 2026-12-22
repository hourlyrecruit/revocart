package com.revocart.identity.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.identity.dto.request.OutboxReplayRequest;
import com.revocart.identity.dto.response.OutboxEventDetailResponse;
import com.revocart.identity.dto.response.OutboxEventSummaryResponse;
import com.revocart.identity.dto.response.OutboxReplayResponse;
import com.revocart.identity.service.OutboxAdminService;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@Tag(name = "04 - Admin Outbox", description = "Manages Admin Outbox operations for this service.")
@RestController
@RequestMapping("/api/v1/admin/outbox-events")
public class AdminOutboxController {

    private final OutboxAdminService outboxAdminService;

    public AdminOutboxController(OutboxAdminService outboxAdminService) {
        this.outboxAdminService = outboxAdminService;
    }

    @PreAuthorize("hasAuthority('IDENTITY_OUTBOX_READ')")
    @Operation(summary = "List failed events")
    @GetMapping("/failed")
    public ResponseEntity<Page<OutboxEventSummaryResponse>> listFailedEvents(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String topic,
            @RequestParam(required = false) String aggregateId,
            @RequestParam(required = false) Instant failedFrom,
            @RequestParam(required = false) Instant failedTo,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(outboxAdminService.listFailedEvents(
                eventType, topic, aggregateId, failedFrom, failedTo, pageable));
    }

    @PreAuthorize("hasAuthority('IDENTITY_OUTBOX_READ')")
    @Operation(summary = "Get outbox event")
    @GetMapping("/{eventId}")
    public ResponseEntity<OutboxEventDetailResponse> getOutboxEvent(@PathVariable UUID eventId) {
        return ResponseEntity.ok(outboxAdminService.getFailedEvent(eventId));
    }

    @PreAuthorize("hasAuthority('IDENTITY_OUTBOX_REPLAY')")
    @Operation(summary = "Replay outbox event")
    @PostMapping("/{eventId}/replay")
    public ResponseEntity<OutboxReplayResponse> replayOutboxEvent(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID eventId,
            @Valid @RequestBody(required = false) OutboxReplayRequest request) {
        UUID actorId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(outboxAdminService.replayFailedEvent(eventId, actorId, request));
    }
}