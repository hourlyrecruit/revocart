package com.revocart.operations.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.request.RescheduleRequest;
import com.revocart.operations.dto.request.UpdateStatusRequest;
import com.revocart.operations.dto.response.AppointmentResponse;
import com.revocart.operations.dto.response.AppointmentSummary;
import com.revocart.operations.dto.response.PageResponse;
import com.revocart.operations.exception.ErrorResponse;
import com.revocart.operations.service.AppointmentService;
import com.revocart.operations.service.SellingRequestService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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

@Tag(name = "01 - Admin Appointment", description = "Manages appointment administration.")
@SecurityRequirement(name = "bearerAuth")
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

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Appointment page returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PageResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an operations authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List appointments",
            description = """
                    PURPOSE:
                    Returns a page of appointments for administration.

                    WHAT THIS API DOES:
                    Filters appointments by status, store, date range, and query text.

                    WHEN TO USE:
                    Use when reviewing operations appointments.

                    AUTHORIZATION:
                    Requires a valid bearer token with an operations authority.
                    """)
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

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Appointment returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AppointmentResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an operations authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Appointment not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get appointment",
            description = """
                    PURPOSE:
                    Returns one appointment by ID.

                    WHAT THIS API DOES:
                    Loads the appointment details.

                    WHEN TO USE:
                    Use when opening an appointment record.

                    AUTHORIZATION:
                    Requires a valid bearer token with an operations authority.
                    """)
    @GetMapping("/{id}")
    public ResponseEntity<AppointmentResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(appointmentService.getAdmin(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Appointment rescheduled.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AppointmentResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an operations authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Appointment not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Reschedule appointment",
            description = """
                    PURPOSE:
                    Reschedules an appointment.

                    WHAT THIS API DOES:
                    Validates the new time and store, updates the appointment, and notifies the linked selling request.

                    WHEN TO USE:
                    Use when an appointment must move to a new slot.

                    AUTHORIZATION:
                    Requires a valid bearer token with an operations authority.
                    """)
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

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Appointment status updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AppointmentResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an operations authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Appointment not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Update appointment status",
            description = """
                    PURPOSE:
                    Updates an appointment's status.

                    WHAT THIS API DOES:
                    Validates and updates the appointment status, then notifies the linked selling request.

                    WHEN TO USE:
                    Use when an appointment is confirmed, completed, or cancelled.

                    AUTHORIZATION:
                    Requires a valid bearer token with an operations authority.
                    """)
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