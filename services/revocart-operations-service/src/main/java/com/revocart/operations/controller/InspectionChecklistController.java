package com.revocart.operations.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.request.ChecklistRequest;
import com.revocart.operations.dto.response.ChecklistResponse;
import com.revocart.operations.dto.response.InspectionResponse;
import com.revocart.operations.dto.response.InspectionSubmission;

import com.revocart.operations.exception.ErrorResponse;
import com.revocart.operations.service.InspectionChecklistService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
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
@SecurityRequirement(name = "bearerAuth")
@RestController
public class InspectionChecklistController {

    private final InspectionChecklistService service;

    public InspectionChecklistController(InspectionChecklistService service) {
        this.service = service;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Checklists returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = ChecklistResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an operations authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List inspection checklists",
            description = "PURPOSE: Lists inspection checklists. WHAT: Filters by category when given. WHEN: When reviewing checklists. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/inspection-checklists")
    public ResponseEntity<List<ChecklistResponse>> list(
            @RequestParam(required = false) UUID categoryId) {
        return ResponseEntity.ok(service.listChecklists(categoryId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Checklist created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ChecklistResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, DUPLICATE_CHECKLIST_ITEM or INVALID_RESPONSE_TYPE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an operations authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Create inspection checklist",
            description = "PURPOSE: Creates an inspection checklist. WHAT: Validates items and stores the checklist. WHEN: When adding a checklist. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/inspection-checklists")
    public ResponseEntity<ChecklistResponse> create(
            @AuthenticationPrincipal Jwt jwt, @RequestBody ChecklistRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createChecklist(actor(jwt), request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Checklist returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ChecklistResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an operations authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "CHECKLIST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Get inspection checklist",
            description = "PURPOSE: Gets one checklist. WHAT: Loads the checklist and items. WHEN: When viewing or editing a checklist. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/inspection-checklists/{id}")
    public ResponseEntity<ChecklistResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getChecklist(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Checklist active state updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ChecklistResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an operations authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "CHECKLIST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set checklist active",
            description = "PURPOSE: Activates or deactivates a checklist. WHAT: Updates the active flag. WHEN: When enabling or disabling a checklist. AUTHORIZATION: Bearer token with an operations authority.")
    @PatchMapping("/api/v1/admin/inspection-checklists/{id}/active")
    public ResponseEntity<ChecklistResponse> setActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setChecklistActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Active checklist returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ChecklistResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an operations authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "CHECKLIST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Get active checklist",
            description = "PURPOSE: Gets the active checklist for a category. WHAT: Finds the active checklist. WHEN: When starting an inspection. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/inspection-checklists/active")
    public ResponseEntity<ChecklistResponse> active(@RequestParam UUID categoryId) {
        return ResponseEntity.ok(service.getActiveChecklist(categoryId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Inspection recorded.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = InspectionResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an operations authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND or CHECKLIST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Record inspection",
            description = "PURPOSE: Records an inspection for a selling request. WHAT: Validates answers and stores the inspection. WHEN: When an inspection is complete. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/selling-requests/{id}/inspections")
    public ResponseEntity<InspectionResponse> recordInspection(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody InspectionSubmission request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.recordInspection(actor(jwt), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Inspections returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = InspectionResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an operations authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "SELLING_REQUEST_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List inspections",
            description = "PURPOSE: Lists inspections for a selling request. WHAT: Returns the inspection records. WHEN: When reviewing inspection history. AUTHORIZATION: Bearer token with an operations authority.")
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
