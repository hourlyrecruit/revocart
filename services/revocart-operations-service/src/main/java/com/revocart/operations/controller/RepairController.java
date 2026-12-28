package com.revocart.operations.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.request.RepairBookingRequest;
import com.revocart.operations.dto.request.RepairEstimateRequest;
import com.revocart.operations.dto.response.RepairBookingResponse;
import com.revocart.operations.exception.ErrorResponse;
import com.revocart.operations.service.RepairService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "10 - Repair", description = "Manages buyer repair bookings and estimates.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/repairs")
public class RepairController {

    private final RepairService repairService;

    public RepairController(RepairService repairService) {
        this.repairService = repairService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Repair booked.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = RepairBookingResponse.class))),
            @ApiResponse(responseCode = "400", description = "REPAIR_INVALID or VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Book repair",
            description = """
                    PURPOSE:
                    Books a device repair.

                    WHAT THIS API DOES:
                    Validates the booking details and creates the repair booking.

                    WHEN TO USE:
                    Use when a buyer requests a repair.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @PostMapping
    public ResponseEntity<RepairBookingResponse> book(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody RepairBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(repairService.book(UUID.fromString(jwt.getSubject()), request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Buyer repair bookings returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = RepairBookingResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "List my repairs",
            description = """
                    PURPOSE:
                    Returns the authenticated buyer's repair bookings.

                    WHAT THIS API DOES:
                    Lists repairs owned by the caller.

                    WHEN TO USE:
                    Use when a buyer views repair bookings.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @GetMapping("/mine")
    public ResponseEntity<List<RepairBookingResponse>> mine(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(repairService.listMine(UUID.fromString(jwt.getSubject())));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Estimate decision recorded.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = RepairBookingResponse.class))),
            @ApiResponse(responseCode = "400", description = "REPAIR_INVALID_STATUS.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "REPAIR_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Respond to repair estimate",
            description = """
                    PURPOSE:
                    Approves or rejects a repair estimate.

                    WHAT THIS API DOES:
                    Records the buyer's decision and updates the repair booking.

                    WHEN TO USE:
                    Use after receiving a repair estimate.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @PostMapping("/{id}/estimate")
    public ResponseEntity<RepairBookingResponse> estimate(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody(required = false) RepairEstimateRequest body) {
        boolean approved = body != null && Boolean.TRUE.equals(body.approved());
        return ResponseEntity.ok(repairService.estimate(UUID.fromString(jwt.getSubject()), id, approved));
    }
}