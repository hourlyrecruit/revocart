package com.revocart.operations.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.client.PricingInternalClient;
import com.revocart.operations.dto.request.StoreActionRequest;
import com.revocart.operations.dto.response.RepairBookingResponse;
import com.revocart.operations.dto.response.StoreResponse;
import com.revocart.operations.exception.ApiException;
import com.revocart.operations.exception.ErrorResponse;
import com.revocart.operations.service.RepairService;
import com.revocart.operations.service.StoreService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Tag(name = "02 - Admin Marketplace", description = "Manages marketplace repair, store, and offer approvals.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/admin/marketplace")
@PreAuthorize("hasRole('ADMIN')")
public class AdminMarketplaceController {

    private final RepairService repairService;
    private final StoreService storeService;
    private final PricingInternalClient pricingClient;

    public AdminMarketplaceController(RepairService repairService,
                                      StoreService storeService,
                                      PricingInternalClient pricingClient) {
        this.repairService = repairService;
        this.storeService = storeService;
        this.pricingClient = pricingClient;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Marketplace administration data returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; ADMIN role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get marketplace administration data",
            description = """
                    PURPOSE:
                    Returns marketplace data for administration.

                    WHAT THIS API DOES:
                    Loads repairs, stores, and offers.

                    WHEN TO USE:
                    Use on the marketplace administration screen.

                    AUTHORIZATION:
                    Requires a valid bearer token with the ADMIN role.
                    """)
    @GetMapping
    public ResponseEntity<Map<String, Object>> adminData() {
        Map<String, Object> data = new HashMap<>();
        data.put("repairs", repairService.listAll());
        data.put("stores", storeService.listAll().stream().map(this::storeRow).toList());
        data.put("offers", pricingClient.listOffers());
        return ResponseEntity.ok(data);
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Repair advanced.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = RepairBookingResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; ADMIN role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "REPAIR_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Advance repair",
            description = """
                    PURPOSE:
                    Advances a repair booking to the next status.

                    WHAT THIS API DOES:
                    Reads the requested action and updates the repair status.

                    WHEN TO USE:
                    Use when an administrator moves a repair forward.

                    AUTHORIZATION:
                    Requires a valid bearer token with the ADMIN role.
                    """)
    @PostMapping("/repairs/{id}")
    public ResponseEntity<RepairBookingResponse> advanceRepair(
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        return ResponseEntity.ok(repairService.updateStatus(id, action(body)));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Store status updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "400", description = "STORE_INVALID_ACTION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; ADMIN role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Update store approval",
            description = """
                    PURPOSE:
                    Approves or deactivates a store.

                    WHAT THIS API DOES:
                    Reads the requested action and updates the store active flag.

                    WHEN TO USE:
                    Use when an administrator approves or rejects a store.

                    IMPORTANT BUSINESS RULES:
                    - Supported actions are APPROVED, REJECTED and INACTIVE.

                    AUTHORIZATION:
                    Requires a valid bearer token with the ADMIN role.
                    """)
    @PostMapping("/stores/{id}")
    public ResponseEntity<Map<String, Object>> updateStore(
            @PathVariable UUID id,
            @RequestBody(required = false) StoreActionRequest body) {
        boolean active = switch (String.valueOf(action(body))) {
            case "APPROVED" -> true;
            case "REJECTED", "INACTIVE" -> false;
            default -> throw invalid("STORE_INVALID_ACTION", "Unsupported store action.");
        };
        return ResponseEntity.ok(storeRow(storeService.setActive(id, active)));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Offer status updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "400", description = "OFFER_INVALID_ACTION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; ADMIN role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Update offer status",
            description = """
                    PURPOSE:
                    Activates or deactivates an offer.

                    WHAT THIS API DOES:
                    Reads the requested action and updates the offer through the pricing service.

                    WHEN TO USE:
                    Use when an administrator approves or disables an offer.

                    IMPORTANT BUSINESS RULES:
                    - Supported actions are ACTIVE and INACTIVE.

                    AUTHORIZATION:
                    Requires a valid bearer token with the ADMIN role.
                    """)
    @PostMapping("/offers/{id}")
    public ResponseEntity<Map<String, Object>> updateOffer(
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        boolean active = switch (String.valueOf(action(body))) {
            case "ACTIVE" -> true;
            case "INACTIVE" -> false;
            default -> throw invalid("OFFER_INVALID_ACTION", "Unsupported offer action.");
        };
        return ResponseEntity.ok(pricingClient.setOfferActive(id, active));
    }

    private String action(Map<String, Object> body) {
        if (body == null) {
            return null;
        }
        Object value = body.getOrDefault("action", body.get("status"));
        return value == null ? null : String.valueOf(value);
    }

    private String action(StoreActionRequest body) {
        if (body == null) {
            return null;
        }
        Object value = body.action() != null ? body.action() : body.status();
        return value == null ? null : String.valueOf(value);
    }

    private Map<String, Object> storeRow(StoreResponse store) {
        String address = Stream.of(store.addressLine1(), store.addressLine2(), store.city(), store.pincode())
                .filter(value -> value != null && !value.isBlank())
                .collect(Collectors.joining(", "));
        Map<String, Object> row = new HashMap<>();
        row.put("id", store.id());
        row.put("name", store.name());
        row.put("address", address);
        row.put("city", store.city());
        row.put("email", store.email());
        row.put("phone", store.phone());
        row.put("status", store.active() ? "APPROVED" : "INACTIVE");
        return row;
    }

    private ApiException invalid(String code, String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, message);
    }
}