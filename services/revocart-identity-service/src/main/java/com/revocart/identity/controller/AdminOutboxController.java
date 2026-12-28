package com.revocart.identity.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.identity.dto.request.OutboxReplayRequest;
import com.revocart.identity.dto.response.OutboxEventDetailResponse;
import com.revocart.identity.dto.response.OutboxEventSummaryResponse;
import com.revocart.identity.dto.response.OutboxReplayResponse;
import com.revocart.identity.exception.ErrorResponse;
import com.revocart.identity.service.OutboxAdminService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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

@Tag(name = "04 - Admin Outbox", description = "Manages failed outbox events and replay operations.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/admin/outbox-events")
public class AdminOutboxController {

    private final OutboxAdminService outboxAdminService;

    public AdminOutboxController(OutboxAdminService outboxAdminService) {
        this.outboxAdminService = outboxAdminService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Failed event page returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Page.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs IDENTITY_OUTBOX_READ.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_OUTBOX_READ')")
    @Operation(summary = "List failed events",
            description = """
                    PURPOSE:
                    Returns a page of failed outbox events.

                    WHAT THIS API DOES:
                    Filters failed events by event type, topic, aggregate ID, and failure time range.

                    WHEN TO USE:
                    Use when an authorized administrator needs to inspect failed event delivery.

                    IMPORTANT BUSINESS RULES:
                    - Only failed events are returned.
                    - Pagination follows Spring Data Page defaults.

                    AUTHORIZATION:
                    Requires ROLE_ADMIN at the gateway and IDENTITY_OUTBOX_READ in the identity service.
                    """)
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

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Outbox event detail returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = OutboxEventDetailResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs IDENTITY_OUTBOX_READ.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Outbox event not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_OUTBOX_READ')")
    @Operation(summary = "Get outbox event",
            description = """
                    PURPOSE:
                    Returns the details of one failed outbox event.

                    WHAT THIS API DOES:
                    Looks up the event by ID and returns its stored payload and failure details.

                    WHEN TO USE:
                    Use when an administrator needs to inspect a failed event before replay.

                    IMPORTANT BUSINESS RULES:
                    - The event must exist.

                    AUTHORIZATION:
                    Requires ROLE_ADMIN at the gateway and IDENTITY_OUTBOX_READ in the identity service.
                    """)
    @GetMapping("/{eventId}")
    public ResponseEntity<OutboxEventDetailResponse> getOutboxEvent(@PathVariable UUID eventId) {
        return ResponseEntity.ok(outboxAdminService.getFailedEvent(eventId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Outbox event replayed.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = OutboxReplayResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs IDENTITY_OUTBOX_REPLAY.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "OUTBOX_EVENT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "OUTBOX_EVENT_NOT_REPLAYABLE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAuthority('IDENTITY_OUTBOX_REPLAY')")
    @Operation(summary = "Replay outbox event",
            description = """
                    PURPOSE:
                    Replays a failed outbox event.

                    WHAT THIS API DOES:
                    Requeues the selected event for delivery using the supplied actor context.

                    WHEN TO USE:
                    Use when an authorized administrator needs to retry a failed event.

                    IMPORTANT BUSINESS RULES:
                    - The event must exist.
                    - Replay is performed by an authorized actor.

                    AUTHORIZATION:
                    Requires ROLE_ADMIN at the gateway and IDENTITY_OUTBOX_REPLAY in the identity service.
                    """)
    @PostMapping("/{eventId}/replay")
    public ResponseEntity<OutboxReplayResponse> replayOutboxEvent(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID eventId,
            @Valid @RequestBody(required = false) OutboxReplayRequest request) {
        UUID actorId = UUID.fromString(jwt.getSubject());
        return ResponseEntity.ok(outboxAdminService.replayFailedEvent(eventId, actorId, request));
    }
}