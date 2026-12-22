package com.revocart.operations.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.request.RescheduleRequest;
import com.revocart.operations.dto.request.UpdateStatusRequest;
import com.revocart.operations.dto.response.AppointmentResponse;
import com.revocart.operations.dto.response.AppointmentSummary;
import com.revocart.operations.dto.response.PageResponse;

import com.revocart.operations.service.AppointmentService;
import com.revocart.operations.service.SellingRequestService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Tag(name = "01 - Admin Appointment", description = "Manages Admin Appointment operations for this service.")
@RestController
@RequestMapping("/api/v1/admin/appointments")
@PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
public class AdminAppointmentController {

    private final AppointmentService appointmentService;
    private final SellingRequestService sellingRequestService;

    public AdminAppointmentController(AppointmentService appointmentService,
                                      SellingRequestService sellingRequestService) {
        this.appointmentService = appointmentService;
        this.sellingRequestService = sellingRequestService;
    }

    @Operation(summary = "List")
    @GetMapping
    public ResponseEntity<PageResponse<AppointmentSummary>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID storeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(appointmentService.listAdmin(status, storeId, from, to, query, page, size));
    }

    @Operation(summary = "Get")
    @GetMapping("/{id}")
    public ResponseEntity<AppointmentResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(appointmentService.getAdmin(id));
    }

    @Operation(summary = "Reschedule")
    @PatchMapping("/{id}/reschedule")
    public ResponseEntity<AppointmentResponse> reschedule(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody RescheduleBody body) {
        UUID actorId = UUID.fromString(jwt.getSubject());
        AppointmentResponse response = appointmentService.rescheduleAdmin(actorId, id,
                new RescheduleRequest(body.scheduledStart(), body.scheduledEnd(),
                        body.storeId(), null, null, null, null, null, body.notes(), body.reason(),
                        actorId, "ADMIN", null, null, null));
        if (response.sellingRequestId() != null) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("appointmentId", id.toString());
            payload.put("scheduledStart", response.scheduledStart().toString());
            payload.put("scheduledEnd", response.scheduledEnd().toString());
            payload.put("reason", body.reason() == null || body.reason().isBlank()
                    ? "Visit rescheduled by RevoCart operations." : body.reason());
            payload.put("actorId", actorId.toString());
            payload.put("actorRole", "ADMIN");
            sellingRequestService.appointmentRescheduledInternal(response.sellingRequestId(), payload);
        }
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Update status")
    @PatchMapping("/{id}/status")
    public ResponseEntity<AppointmentResponse> updateStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody UpdateStatusRequest request) {
        UUID actorId = UUID.fromString(jwt.getSubject());
        AppointmentResponse response = appointmentService.updateStatusAdmin(actorId, id, request);
        if (response.sellingRequestId() != null) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("appointmentId", id.toString());
            payload.put("status", response.status());
            payload.put("reason", request.reason() == null || request.reason().isBlank()
                    ? "Appointment " + response.status() : request.reason());
            payload.put("actorId", actorId.toString());
            payload.put("actorRole", "ADMIN");
            sellingRequestService.appointmentStatusInternal(response.sellingRequestId(), payload);
        }
        return ResponseEntity.ok(response);
    }

    public record RescheduleBody(java.time.Instant scheduledStart, java.time.Instant scheduledEnd,
                                 UUID storeId, String notes, String reason) {
    }
}
