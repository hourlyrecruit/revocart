package com.revocart.operations.controller;

import com.revocart.operations.service.InspectionChecklistService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class InspectionChecklistController {

    private final InspectionChecklistService service;

    public InspectionChecklistController(InspectionChecklistService service) {
        this.service = service;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/inspection-checklists")
    public ResponseEntity<List<InspectionChecklistService.ChecklistResponse>> list(
            @RequestParam(required = false) UUID categoryId) {
        return ResponseEntity.ok(service.listChecklists(categoryId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/inspection-checklists")
    public ResponseEntity<InspectionChecklistService.ChecklistResponse> create(
            @AuthenticationPrincipal Jwt jwt, @RequestBody InspectionChecklistService.ChecklistRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createChecklist(actor(jwt), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/inspection-checklists/{id}")
    public ResponseEntity<InspectionChecklistService.ChecklistResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getChecklist(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/api/v1/admin/inspection-checklists/{id}/active")
    public ResponseEntity<InspectionChecklistService.ChecklistResponse> setActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setChecklistActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/inspection-checklists/active")
    public ResponseEntity<InspectionChecklistService.ChecklistResponse> active(@RequestParam UUID categoryId) {
        return ResponseEntity.ok(service.getActiveChecklist(categoryId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/selling-requests/{id}/inspections")
    public ResponseEntity<InspectionChecklistService.InspectionResponse> recordInspection(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody InspectionChecklistService.InspectionSubmission request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.recordInspection(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/selling-requests/{id}/inspections")
    public ResponseEntity<List<InspectionChecklistService.InspectionResponse>> listInspections(@PathVariable UUID id) {
        return ResponseEntity.ok(service.listInspections(id));
    }

    private UUID actor(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
