package com.revocart.supportnotification.controller;

import com.revocart.supportnotification.service.SupportService;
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

@RestController
@RequestMapping("/api/v1/admin/support/tickets")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSupportController {

    private final SupportService supportService;

    public AdminSupportController(SupportService supportService) {
        this.supportService = supportService;
    }

    @GetMapping
    public ResponseEntity<SupportService.PageResponse<SupportService.TicketSummary>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(supportService.listAdmin(status, query, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SupportService.TicketDetail> get(@PathVariable UUID id) {
        return ResponseEntity.ok(supportService.getAdmin(id));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<SupportService.TicketDetail> updateStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody SupportService.UpdateStatusRequest request) {
        return ResponseEntity.ok(supportService.updateStatusAdmin(UUID.fromString(jwt.getSubject()),
                id, request.status(), request.note()));
    }

    @PostMapping("/{id}/messages")
    public ResponseEntity<SupportService.TicketDetail> addMessage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody SupportService.AddMessageRequest request) {
        return ResponseEntity.ok(supportService.addAdminMessage(UUID.fromString(jwt.getSubject()), id,
                request.message(), request.internal() != null && request.internal()));
    }
}
