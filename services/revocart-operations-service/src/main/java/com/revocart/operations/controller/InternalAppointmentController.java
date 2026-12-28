package com.revocart.operations.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.request.UpsertAppointmentRequest;
import com.revocart.operations.dto.response.AppointmentResponse;
import com.revocart.operations.dto.response.SlotResponse;
import com.revocart.operations.dto.response.StoreResponse;
import com.revocart.operations.exception.ApiException;
import com.revocart.operations.exception.ErrorResponse;
import com.revocart.operations.service.AppointmentService;
import com.revocart.operations.service.StoreService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Tag(name = "07 - Internal Appointment", description = "Manages internal appointment, store, and slot lookups.")
@RestController
@RequestMapping("/internal/v1")
public class InternalAppointmentController {

    private final AppointmentService appointmentService;
    private final StoreService storeService;
    private final String internalToken;

    public InternalAppointmentController(AppointmentService appointmentService,
                                         StoreService storeService,
                                         @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.appointmentService = appointmentService;
        this.storeService = storeService;
        this.internalToken = internalToken;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Appointment upserted.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AppointmentResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Upsert appointment",
            description = """
                    PURPOSE:
                    Creates or updates an appointment for internal callers.

                    WHAT THIS API DOES:
                    Validates the request and upserts the appointment.

                    WHEN TO USE:
                    Use from internal services that create or update appointments.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @PostMapping("/appointments")
    public ResponseEntity<AppointmentResponse> upsert(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestBody UpsertAppointmentRequest request) {
        verify(token);
        return ResponseEntity.status(HttpStatus.CREATED).body(appointmentService.upsertInternal(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Appointment returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AppointmentResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get appointment by selling request",
            description = """
                    PURPOSE:
                    Returns the appointment linked to a selling request.

                    WHAT THIS API DOES:
                    Looks up the appointment by selling request ID.

                    WHEN TO USE:
                    Use from internal services that need appointment data.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/appointments/by-request/{sellingRequestId}")
    public ResponseEntity<AppointmentResponse> byRequest(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID sellingRequestId) {
        verify(token);
        return ResponseEntity.of(java.util.Optional.ofNullable(
                appointmentService.getByRequestInternal(sellingRequestId)));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Appointment statistics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get appointment stats",
            description = """
                    PURPOSE:
                    Returns aggregate appointment statistics for internal callers.

                    WHAT THIS API DOES:
                    Counts appointments for reporting.

                    WHEN TO USE:
                    Use from internal services that need appointment metrics.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/appointments/stats")
    public ResponseEntity<Map<String, Object>> stats(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verify(token);
        return ResponseEntity.ok(appointmentService.stats());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Store returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = StoreResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "STORE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get store",
            description = """
                    PURPOSE:
                    Returns one store by ID for internal callers.

                    WHAT THIS API DOES:
                    Loads the store details.

                    WHEN TO USE:
                    Use from internal services that need store data.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/stores/{id}")
    public ResponseEntity<StoreResponse> store(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID id) {
        verify(token);
        return ResponseEntity.ok(storeService.get(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Slots returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = SlotResponse.class)))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "STORE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get store slots",
            description = """
                    PURPOSE:
                    Returns appointment slots for a store on a date.

                    WHAT THIS API DOES:
                    Lists available slots for the supplied date.

                    WHEN TO USE:
                    Use from internal services that book store visits.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/stores/{id}/slots")
    public ResponseEntity<List<SlotResponse>> slots(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID id,
            @RequestParam LocalDate date) {
        verify(token);
        return ResponseEntity.ok(storeService.slots(id, date));
    }

    private void verify(String providedToken) {
        if (providedToken == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8),
                providedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID", "Internal service token is invalid.");
        }
    }
}