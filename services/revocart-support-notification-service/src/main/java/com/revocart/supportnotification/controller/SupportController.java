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
import org.springframework.http.HttpStatus;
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

import java.util.UUID;

@Tag(name = "05 - Support", description = "Manages Support operations for this service.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/support/tickets")
@PreAuthorize("hasRole('BUYER')")
public class SupportController {

    private final SupportService supportService;

    public SupportController(SupportService supportService) {
        this.supportService = supportService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Support tickets returned."),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List", description = "PURPOSE: Lists the caller's support tickets. WHAT: Filters by status. WHEN: When a buyer reviews support tickets. AUTHORIZATION: Bearer token with the BUYER role.")
    @GetMapping(produces = "application/json")
    public ResponseEntity<com.revocart.supportnotification.dto.response.PageResponse<com.revocart.supportnotification.dto.response.TicketSummary>> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(supportService.listOwn(UUID.fromString(jwt.getSubject()), status, page, size));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Support ticket created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.TicketDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or INVALID_TICKET_CATEGORY.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Create", description = "PURPOSE: Creates a support ticket. WHAT: Validates and stores the ticket. WHEN: When a buyer needs support. AUTHORIZATION: Bearer token with the BUYER role.")
    @PostMapping
    public ResponseEntity<com.revocart.supportnotification.dto.response.TicketDetail> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody com.revocart.supportnotification.dto.request.CreateTicketRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(supportService.createTicket(UUID.fromString(jwt.getSubject()), request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Support ticket returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.TicketDetail.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "TICKET_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get", description = "PURPOSE: Gets one of the caller's support tickets. WHAT: Checks ownership and loads the ticket. WHEN: When a buyer opens a ticket. AUTHORIZATION: Bearer token with the BUYER role.")
    @GetMapping("/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.TicketDetail> get(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(supportService.getOwn(UUID.fromString(jwt.getSubject()), id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Message added.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.supportnotification.dto.response.TicketDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "TICKET_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "TICKET_CLOSED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Add message", description = "PURPOSE: Adds a buyer message to a ticket. WHAT: Validates and stores the message. WHEN: When a buyer replies to support. AUTHORIZATION: Bearer token with the BUYER role.")
    @PostMapping("/{id}/messages")
    public ResponseEntity<com.revocart.supportnotification.dto.response.TicketDetail> addMessage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.AddMessageRequest request) {
        return ResponseEntity.ok(supportService.addOwnMessage(UUID.fromString(jwt.getSubject()), id, request.message()));
    }
}
