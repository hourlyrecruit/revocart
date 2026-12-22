package com.revocart.operations.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.request.ChecklistRequest;
import com.revocart.operations.dto.response.ChecklistResponse;
import com.revocart.operations.dto.response.InspectionResponse;
import com.revocart.operations.dto.response.InspectionSubmission;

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

@Tag(name = "06 - Inspection Checklist", description = "Manages Inspection Checklist operations for this service.")
@RestController
public class InspectionChecklistController {

    private final InspectionChecklistService service;

    public InspectionChecklistController(InspectionChecklistService service) {
        this.service = service;
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List")
    @GetMapping("/api/v1/admin/inspection-checklists")
    public ResponseEntity<List<ChecklistResponse>> list(
            @RequestParam(required = false) UUID categoryId) {
        return ResponseEntity.ok(service.listChecklists(categoryId));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Create")
    @PostMapping("/api/v1/admin/inspection-checklists")
    public ResponseEntity<ChecklistResponse> create(
            @AuthenticationPrincipal Jwt jwt, @RequestBody ChecklistRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createChecklist(actor(jwt), request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Get")
    @GetMapping("/api/v1/admin/inspection-checklists/{id}")
    public ResponseEntity<ChecklistResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getChecklist(id));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set active")
    @PatchMapping("/api/v1/admin/inspection-checklists/{id}/active")
    public ResponseEntity<ChecklistResponse> setActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setChecklistActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Active")
    @GetMapping("/api/v1/admin/inspection-checklists/active")
    public ResponseEntity<ChecklistResponse> active(@RequestParam UUID categoryId) {
        return ResponseEntity.ok(service.getActiveChecklist(categoryId));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Record inspection")
    @PostMapping("/api/v1/admin/selling-requests/{id}/inspections")
    public ResponseEntity<InspectionResponse> recordInspection(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody InspectionSubmission request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.recordInspection(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List inspections")
    @GetMapping("/api/v1/admin/selling-requests/{id}/inspections")
    public ResponseEntity<List<InspectionResponse>> listInspections(@PathVariable UUID id) {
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
