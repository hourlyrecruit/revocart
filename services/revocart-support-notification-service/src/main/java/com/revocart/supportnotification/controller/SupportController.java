package com.revocart.supportnotification.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.supportnotification.service.SupportService;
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
@RestController
@RequestMapping("/api/v1/support/tickets")
@PreAuthorize("hasRole('BUYER')")
public class SupportController {

    private final SupportService supportService;

    public SupportController(SupportService supportService) {
        this.supportService = supportService;
    }

    @Operation(summary = "List")
    @GetMapping
    public ResponseEntity<com.revocart.supportnotification.dto.response.PageResponse<com.revocart.supportnotification.dto.response.TicketSummary>> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(supportService.listOwn(UUID.fromString(jwt.getSubject()), status, page, size));
    }

    @Operation(summary = "Create")
    @PostMapping
    public ResponseEntity<com.revocart.supportnotification.dto.response.TicketDetail> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody com.revocart.supportnotification.dto.request.CreateTicketRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(supportService.createTicket(UUID.fromString(jwt.getSubject()), request));
    }

    @Operation(summary = "Get")
    @GetMapping("/{id}")
    public ResponseEntity<com.revocart.supportnotification.dto.response.TicketDetail> get(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(supportService.getOwn(UUID.fromString(jwt.getSubject()), id));
    }

    @Operation(summary = "Add message")
    @PostMapping("/{id}/messages")
    public ResponseEntity<com.revocart.supportnotification.dto.response.TicketDetail> addMessage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.supportnotification.dto.request.AddMessageRequest request) {
        return ResponseEntity.ok(supportService.addOwnMessage(UUID.fromString(jwt.getSubject()), id, request.message()));
    }
}
