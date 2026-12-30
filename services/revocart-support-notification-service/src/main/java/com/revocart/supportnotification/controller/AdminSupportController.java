package com.revocart.supportnotification.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.supportnotification.exception.ErrorResponse;
import com.revocart.supportnotification.service.SupportService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "01 - Admin Support", description = "Manages Admin Support operations for this service.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/admin/support/tickets")
@PreAuthorize("hasRole('ADMIN') and hasAnyAuthority('SUPPORT_READ', 'SUPPORT_ESCALATE', 'RETURN_APPROVE')")
public class AdminSupportController {

    private final SupportService supportService;

    public AdminSupportController(SupportService supportService) {
        this.supportService = supportService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Support tickets returned."),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List", description = "PURPOSE: Lists support tickets for staff. WHAT: Filters by status and query text. WHEN: When staff reviews the support queue. AUTHORIZATION: Bearer token with a support authority.")
    @GetMapping(produces = "application/json")
    public ResponseEntity<com.revocart.supportnotification.dto.response.PageResponse<com.revocart.supportnotification.dto.response.TicketSummary>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(supportService.listAdmin(status, query, page, size));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Support ticket returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.TicketDetail.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "TICKET_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get", description = "PURPOSE: Gets one support ticket for staff. WHAT: Loads full ticket details. WHEN: When staff opens a ticket. AUTHORIZATION: Bearer token with a support authority.")
    @GetMapping("/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.TicketDetail> get(@PathVariable UUID id) {
        return ResponseEntity.ok(supportService.getAdmin(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ticket status updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.TicketDetail.class))),
            @ApiResponse(responseCode = "400", description = "INVALID_TICKET_STATUS.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "TICKET_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVALID_TICKET_TRANSITION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Update status", description = "PURPOSE: Updates a support ticket status. WHAT: Applies the status change and optional note. WHEN: When staff moves a ticket to a new stage. AUTHORIZATION: Bearer token with a support authority.")
    @PatchMapping("/{id}/status")
    public ResponseEntity<com.revocart.supportnotification.dto.response.TicketDetail> updateStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.UpdateStatusRequest request) {
        return ResponseEntity.ok(supportService.updateStatusAdmin(UUID.fromString(jwt.getSubject()),
                id, request.status(), request.note()));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Admin message added.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.TicketDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a support authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "TICKET_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "TICKET_CLOSED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Add message", description = "PURPOSE: Adds a staff message to a ticket. WHAT: Stores the message and internal flag. WHEN: When staff replies to a buyer or adds an internal note. AUTHORIZATION: Bearer token with a support authority.")
    @PostMapping("/{id}/messages")
    public ResponseEntity<com.revocart.supportnotification.dto.response.TicketDetail> addMessage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.AddMessageRequest request) {
        return ResponseEntity.ok(supportService.addAdminMessage(UUID.fromString(jwt.getSubject()), id,
                request.message(), request.internal() != null && request.internal()));
    }
}
