package com.revocart.inventoryrefurb.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.inventoryrefurb.dto.request.AcquiredDeviceIntakeRequest;
import com.revocart.inventoryrefurb.dto.request.ReservationActionRequest;
import com.revocart.inventoryrefurb.dto.request.ReservationRequest;
import com.revocart.inventoryrefurb.dto.response.AvailabilityResponse;
import com.revocart.inventoryrefurb.dto.response.DeviceDetail;
import com.revocart.inventoryrefurb.dto.response.InventoryStatsResponse;
import com.revocart.inventoryrefurb.dto.response.ReservationResponse;
import com.revocart.inventoryrefurb.dto.response.StockItemResponse;
import com.revocart.inventoryrefurb.exception.ApiException;
import com.revocart.inventoryrefurb.exception.ErrorResponse;
import com.revocart.inventoryrefurb.service.InventoryService;
import com.revocart.inventoryrefurb.service.InventoryStockService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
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
import java.util.List;
import java.util.UUID;

@Tag(name = "02 - Internal Inventory", description = "Manages internal inventory, reservation, and intake operations.")
@RestController
@RequestMapping("/internal/v1/inventory")
public class InternalInventoryController {

    private final InventoryService inventoryService;
    private final InventoryStockService inventoryStockService;
    private final String internalToken;

    public InternalInventoryController(InventoryService inventoryService,
                                       InventoryStockService inventoryStockService,
                                       @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.inventoryService = inventoryService;
        this.inventoryStockService = inventoryStockService;
        this.internalToken = internalToken;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Inventory statistics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = InventoryStatsResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get inventory stats",
            description = """
                    PURPOSE:
                    Returns aggregate inventory statistics for internal callers.

                    WHAT THIS API DOES:
                    Counts devices and stock.

                    WHEN TO USE:
                    Use from internal services that need inventory metrics.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/stats")
    public ResponseEntity<InventoryStatsResponse> stats(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verify(token);
        return ResponseEntity.ok(inventoryService.stats());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Availability returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = AvailabilityResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get availability",
            description = """
                    PURPOSE:
                    Returns stock availability for a catalog product.

                    WHAT THIS API DOES:
                    Calculates available, reserved, and total quantities, optionally for one store.

                    WHEN TO USE:
                    Use from internal services before reservation or checkout.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/availability/{catalogProductId}")
    public ResponseEntity<AvailabilityResponse> availability(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID catalogProductId,
            @RequestParam(required = false) UUID storeId) {
        verify(token);
        return ResponseEntity.ok(inventoryStockService.availability(catalogProductId, storeId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Stock items returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = StockItemResponse.class)))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List stock",
            description = """
                    PURPOSE:
                    Returns quantity stock items for internal callers.

                    WHAT THIS API DOES:
                    Filters stock by catalog product, warehouse, and store.

                    WHEN TO USE:
                    Use from internal services that need stock data.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/stock")
    public ResponseEntity<List<StockItemResponse>> stock(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestParam(required = false) UUID catalogProductId,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) UUID storeId) {
        verify(token);
        return ResponseEntity.ok(inventoryStockService.listStock(catalogProductId, warehouseId, storeId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Stock reserved.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ReservationResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, INVALID_REFERENCE_TYPE, INVALID_RESERVATION_EXPIRY or INVALID_QUANTITY.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "RESERVATION_CONFLICT.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Reserve stock",
            description = """
                    PURPOSE:
                    Creates a stock reservation.

                    WHAT THIS API DOES:
                    Validates the reservation request, checks availability, and reserves stock.

                    WHEN TO USE:
                    Use during order placement.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @PostMapping("/reservations")
    public ResponseEntity<ReservationResponse> reserve(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @Valid @RequestBody ReservationRequest request) {
        verify(token);
        return ResponseEntity.status(HttpStatus.CREATED).body(inventoryStockService.reserve(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Reservation returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ReservationResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Reservation not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get reservation",
            description = """
                    PURPOSE:
                    Returns a stock reservation by reference.

                    WHAT THIS API DOES:
                    Loads the reservation details.

                    WHEN TO USE:
                    Use from internal services that need reservation state.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/reservations/{reservationReference}")
    public ResponseEntity<ReservationResponse> getReservation(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable String reservationReference) {
        verify(token);
        return ResponseEntity.ok(inventoryStockService.getReservation(reservationReference));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Reservation released.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ReservationResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Reservation not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "RESERVATION_NOT_ACTIVE or RESERVATION_STOCK_MISMATCH.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Release reservation",
            description = """
                    PURPOSE:
                    Releases an active stock reservation.

                    WHAT THIS API DOES:
                    Restores reserved stock and marks the reservation released.

                    WHEN TO USE:
                    Use when an order is cancelled or expires.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @PostMapping("/reservations/{reservationReference}/release")
    public ResponseEntity<ReservationResponse> releaseReservation(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable String reservationReference,
            @RequestBody(required = false) ReservationActionRequest request) {
        verify(token);
        String reason = request == null ? null : request.reason();
        return ResponseEntity.ok(inventoryStockService.releaseReservation(
                reservationReference, reason, null));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Reservation committed.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ReservationResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Reservation not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "RESERVATION_NOT_ACTIVE or RESERVATION_STOCK_MISMATCH.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Commit reservation",
            description = """
                    PURPOSE:
                    Commits an active stock reservation.

                    WHAT THIS API DOES:
                    Converts reserved stock into consumed stock and marks the reservation committed.

                    WHEN TO USE:
                    Use when an order is confirmed.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @PostMapping("/reservations/{reservationReference}/commit")
    public ResponseEntity<ReservationResponse> commitReservation(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable String reservationReference,
            @RequestBody(required = false) ReservationActionRequest request) {
        verify(token);
        String reason = request == null ? null : request.reason();
        return ResponseEntity.ok(inventoryStockService.commitReservation(
                reservationReference, reason, null));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Supplier stock received.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = com.revocart.inventoryrefurb.dto.response.SupplierReceiptResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Create supplier stock",
            description = """
                    PURPOSE:
                    Receives supplier stock for internal callers.

                    WHAT THIS API DOES:
                    Validates the supplier stock request and records received devices.

                    WHEN TO USE:
                    Use from internal services that receive supplier stock.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @PostMapping("/supplier-stock")
    public ResponseEntity<com.revocart.inventoryrefurb.dto.response.SupplierReceiptResponse> createSupplierStock(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @Valid @RequestBody com.revocart.inventoryrefurb.dto.request.SupplierStockRequest request) {
        verify(token);
        return ResponseEntity.status(HttpStatus.CREATED).body(
                inventoryService.createSupplierStock(null, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Acquired device intake recorded.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = DeviceDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Intake acquired device",
            description = """
                    PURPOSE:
                    Records the intake of an acquired device.

                    WHAT THIS API DOES:
                    Validates the intake request and creates the inventory device.

                    WHEN TO USE:
                    Use when a customer sells a device to RevoCart.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @PostMapping("/acquired-devices")
    public ResponseEntity<DeviceDetail> intakeAcquiredDevice(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @Valid @RequestBody AcquiredDeviceIntakeRequest request) {
        verify(token);
        return ResponseEntity.status(HttpStatus.CREATED).body(
                inventoryService.intakeAcquiredDeviceInternal(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Acquired device returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = DeviceDetail.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "INVENTORY_DEVICE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get acquired device",
            description = """
                    PURPOSE:
                    Returns the inventory device linked to a selling request.

                    WHAT THIS API DOES:
                    Looks up the device by selling request ID.

                    WHEN TO USE:
                    Use from internal services that track acquired devices.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/acquired-devices/{sellingRequestId}")
    public ResponseEntity<DeviceDetail> getAcquiredDevice(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID sellingRequestId) {
        verify(token);
        return ResponseEntity.ok(inventoryService.getBySellingRequestIdInternal(sellingRequestId));
    }

    private void verify(String providedToken) {
        if (providedToken == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8),
                providedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID", "Internal service token is invalid.");
        }
    }
}