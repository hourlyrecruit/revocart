package com.revocart.inventoryrefurb.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.inventoryrefurb.dto.request.ApproveRequest;
import com.revocart.inventoryrefurb.dto.request.InspectionRequest;
import com.revocart.inventoryrefurb.dto.request.MoveRequest;
import com.revocart.inventoryrefurb.dto.request.ProductConfigRequest;
import com.revocart.inventoryrefurb.dto.request.QualityCheckRequest;
import com.revocart.inventoryrefurb.dto.request.QuantityReceiptRequest;
import com.revocart.inventoryrefurb.dto.request.RefurbishmentCompleteRequest;
import com.revocart.inventoryrefurb.dto.request.RefurbishmentStartRequest;
import com.revocart.inventoryrefurb.dto.request.ScrapRequest;
import com.revocart.inventoryrefurb.dto.request.StockAdjustmentRequest;
import com.revocart.inventoryrefurb.dto.request.StockTransferRequest;
import com.revocart.inventoryrefurb.dto.request.StoreMappingRequest;
import com.revocart.inventoryrefurb.dto.request.SupplierStockRequest;
import com.revocart.inventoryrefurb.dto.request.ThresholdRequest;
import com.revocart.inventoryrefurb.dto.request.WarehouseRequest;
import com.revocart.inventoryrefurb.dto.response.DeviceDetail;
import com.revocart.inventoryrefurb.dto.response.DeviceSummary;
import com.revocart.inventoryrefurb.dto.response.InventoryStatsResponse;
import com.revocart.inventoryrefurb.dto.response.PageResponse;
import com.revocart.inventoryrefurb.dto.response.ProductConfigResponse;
import com.revocart.inventoryrefurb.dto.response.QuantityReceiptResponse;
import com.revocart.inventoryrefurb.dto.response.StockItemResponse;
import com.revocart.inventoryrefurb.dto.response.StockTransferResponse;
import com.revocart.inventoryrefurb.dto.response.SupplierReceiptResponse;
import com.revocart.inventoryrefurb.dto.response.WarehouseResponse;
import com.revocart.inventoryrefurb.exception.ErrorResponse;
import com.revocart.inventoryrefurb.service.InventoryService;
import com.revocart.inventoryrefurb.service.InventoryStockService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "01 - Admin Inventory", description = "Manages inventory devices, refurbishment, warehouses, and stock administration.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/admin/inventory")
@PreAuthorize("hasAnyAuthority('INVENTORY_ADJUST', 'INVENTORY_TRANSFER', 'REFURB_INTAKE', 'REFURB_TECH', 'QUALITY_APPROVE')")
public class AdminInventoryController {

    private final InventoryService inventoryService;
    private final InventoryStockService inventoryStockService;

    public AdminInventoryController(InventoryService inventoryService,
                                    InventoryStockService inventoryStockService) {
        this.inventoryService = inventoryService;
        this.inventoryStockService = inventoryStockService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Device page returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PageResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, INVALID_STATUS_FILTER, INVALID_SOURCE_FILTER or INVALID_CONDITION_FILTER.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List devices",
            description = """
                    PURPOSE:
                    Returns a page of inventory devices.

                    WHAT THIS API DOES:
                    Filters devices by status, source type, condition grade, warehouse, catalog product, and query text.

                    WHEN TO USE:
                    Use when reviewing inventory devices in administration.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @GetMapping("/devices")
    public ResponseEntity<PageResponse<DeviceSummary>> listDevices(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String sourceType,
            @RequestParam(required = false) String conditionGrade,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) UUID catalogProductId,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(inventoryService.listDevices(
                status, sourceType, conditionGrade, warehouseId, catalogProductId, query, page, size));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Device detail returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = DeviceDetail.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "INVENTORY_DEVICE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get device",
            description = """
                    PURPOSE:
                    Returns one inventory device by ID.

                    WHAT THIS API DOES:
                    Loads the device detail, including inspection, quality, and refurbishment data.

                    WHEN TO USE:
                    Use when opening a device record.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @GetMapping("/devices/{id}")
    public ResponseEntity<DeviceDetail> getDevice(@PathVariable UUID id) {
        return ResponseEntity.ok(inventoryService.getDevice(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Inventory statistics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = InventoryStatsResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get inventory stats",
            description = """
                    PURPOSE:
                    Returns aggregate inventory statistics.

                    WHAT THIS API DOES:
                    Counts devices and stock for administration.

                    WHEN TO USE:
                    Use on inventory dashboards.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @GetMapping("/stats")
    public ResponseEntity<InventoryStatsResponse> stats() {
        return ResponseEntity.ok(inventoryService.stats());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Supplier stock received.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = SupplierReceiptResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "CATALOG_PRODUCT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "CATALOG_SERVICE_ERROR.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "CATALOG_SERVICE_UNAVAILABLE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Create supplier stock",
            description = """
                    PURPOSE:
                    Receives supplier stock and creates inventory devices.

                    WHAT THIS API DOES:
                    Validates the supplier stock request and records the received devices.

                    WHEN TO USE:
                    Use when stock arrives from a supplier.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @PostMapping("/supplier-stock")
    public ResponseEntity<SupplierReceiptResponse> createSupplierStock(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SupplierStockRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                inventoryService.createSupplierStock(actorId(jwt), request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Device inspected.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = DeviceDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "INVENTORY_DEVICE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Inspect device",
            description = """
                    PURPOSE:
                    Records an inspection for an inventory device.

                    WHAT THIS API DOES:
                    Validates the inspection request and updates the device inspection details.

                    WHEN TO USE:
                    Use when a technician inspects an intake device.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @PostMapping("/devices/{id}/inspection")
    public ResponseEntity<DeviceDetail> inspectDevice(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody InspectionRequest request) {
        return ResponseEntity.ok(inventoryService.inspectDevice(actorId(jwt), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Quality check recorded.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = DeviceDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "INVENTORY_DEVICE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Record quality check",
            description = """
                    PURPOSE:
                    Records a quality check for an inventory device.

                    WHAT THIS API DOES:
                    Validates the quality check request and updates the device record.

                    WHEN TO USE:
                    Use during device intake or refurbishment.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @PostMapping("/devices/{id}/quality-checks")
    public ResponseEntity<DeviceDetail> recordQualityCheck(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody QualityCheckRequest request) {
        return ResponseEntity.ok(inventoryService.recordQualityCheck(actorId(jwt), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Refurbishment started.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = DeviceDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "INVENTORY_DEVICE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Start refurbishment",
            description = """
                    PURPOSE:
                    Starts refurbishment for a device.

                    WHAT THIS API DOES:
                    Validates the request and updates the device refurbishment state.

                    WHEN TO USE:
                    Use when a technician starts work on a device.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @PostMapping("/devices/{id}/refurbishment/start")
    public ResponseEntity<DeviceDetail> startRefurbishment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody RefurbishmentStartRequest request) {
        return ResponseEntity.ok(inventoryService.startRefurbishment(actorId(jwt), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Refurbishment completed.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = DeviceDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "INVENTORY_DEVICE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Complete refurbishment",
            description = """
                    PURPOSE:
                    Completes refurbishment for a device.

                    WHAT THIS API DOES:
                    Validates the optional completion request and updates the device state.

                    WHEN TO USE:
                    Use when refurbishment work is finished.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @PostMapping("/devices/{id}/refurbishment/complete")
    public ResponseEntity<DeviceDetail> completeRefurbishment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) RefurbishmentCompleteRequest request) {
        return ResponseEntity.ok(inventoryService.completeRefurbishment(actorId(jwt), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Device approved for availability.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = DeviceDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "INVENTORY_DEVICE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Approve for availability",
            description = """
                    PURPOSE:
                    Approves a device to become available for sale.

                    WHAT THIS API DOES:
                    Validates the optional approval request and updates the device state.

                    WHEN TO USE:
                    Use after quality approval.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @PostMapping("/devices/{id}/approve")
    public ResponseEntity<DeviceDetail> approveForAvailability(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) ApproveRequest request) {
        return ResponseEntity.ok(inventoryService.approveForAvailability(actorId(jwt), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Device scrapped.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = DeviceDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "INVENTORY_DEVICE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Scrap device",
            description = """
                    PURPOSE:
                    Scraps an inventory device.

                    WHAT THIS API DOES:
                    Validates the scrap request and marks the device as scrapped.

                    WHEN TO USE:
                    Use when a device cannot be refurbished or sold.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @PostMapping("/devices/{id}/scrap")
    public ResponseEntity<DeviceDetail> scrapDevice(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody ScrapRequest request) {
        return ResponseEntity.ok(inventoryService.scrapDevice(actorId(jwt), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Device moved.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = DeviceDetail.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "INVENTORY_DEVICE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Move device",
            description = """
                    PURPOSE:
                    Moves a device to another location.

                    WHAT THIS API DOES:
                    Validates the move request and updates the device location.

                    WHEN TO USE:
                    Use when transferring a device between locations.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @PostMapping("/devices/{id}/move")
    public ResponseEntity<DeviceDetail> moveDevice(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody MoveRequest request) {
        return ResponseEntity.ok(inventoryService.moveDevice(actorId(jwt), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Warehouses returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = WarehouseResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List warehouses",
            description = """
                    PURPOSE:
                    Returns all inventory warehouses and locations.

                    WHAT THIS API DOES:
                    Lists configured warehouses and stores.

                    WHEN TO USE:
                    Use when reviewing inventory locations.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @GetMapping("/warehouses")
    public ResponseEntity<List<WarehouseResponse>> listWarehouses() {
        return ResponseEntity.ok(inventoryService.listWarehouses());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Warehouse created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = WarehouseResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, INVALID_LOCATION_TYPE or STORE_REFERENCE_NOT_ALLOWED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "WAREHOUSE_CODE_EXISTS.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Create warehouse",
            description = """
                    PURPOSE:
                    Creates an inventory warehouse or store location.

                    WHAT THIS API DOES:
                    Validates and stores the location.

                    WHEN TO USE:
                    Use when adding an inventory location.

                    IMPORTANT BUSINESS RULES:
                    - Warehouse codes must be unique.
                    - Location type and store references are validated.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @PostMapping("/warehouses")
    public ResponseEntity<WarehouseResponse> createWarehouse(
            @Valid @RequestBody WarehouseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(inventoryService.createWarehouse(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Store mapped to warehouse.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = WarehouseResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "WAREHOUSE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "LOCATION_NOT_A_STORE or STORE_ALREADY_MAPPED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Map store location",
            description = """
                    PURPOSE:
                    Maps a store to a warehouse location.

                    WHAT THIS API DOES:
                    Validates the store and updates the warehouse mapping.

                    WHEN TO USE:
                    Use when linking a store to a warehouse.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @PostMapping("/warehouses/{id}/store-mapping")
    public ResponseEntity<WarehouseResponse> mapStoreLocation(
            @PathVariable UUID id,
            @RequestBody StoreMappingRequest request) {
        return ResponseEntity.ok(inventoryService.mapStoreLocation(id, request.storeId()));
    }

    // ---------------------------------------------------------------- Quantity stock

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Stock items returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = StockItemResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List stock",
            description = """
                    PURPOSE:
                    Returns quantity stock items.

                    WHAT THIS API DOES:
                    Filters stock by catalog product, warehouse, and store.

                    WHEN TO USE:
                    Use when reviewing stock levels.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @GetMapping("/stock")
    public ResponseEntity<List<StockItemResponse>> listStock(
            @RequestParam(required = false) UUID catalogProductId,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) UUID storeId) {
        return ResponseEntity.ok(inventoryStockService.listStock(catalogProductId, warehouseId, storeId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Low stock items returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = StockItemResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List low stock",
            description = """
                    PURPOSE:
                    Returns stock items below their threshold.

                    WHAT THIS API DOES:
                    Filters low stock by store when supplied.

                    WHEN TO USE:
                    Use to find stock items that need replenishment.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @GetMapping("/stock/low-stock")
    public ResponseEntity<List<StockItemResponse>> lowStock(
            @RequestParam(required = false) UUID storeId) {
        return ResponseEntity.ok(inventoryStockService.lowStock(storeId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Quantity stock received.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = QuantityReceiptResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Receive quantity stock",
            description = """
                    PURPOSE:
                    Receives quantity stock into inventory.

                    WHAT THIS API DOES:
                    Validates the receipt request and increases stock.

                    WHEN TO USE:
                    Use when new quantity stock arrives.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @PostMapping("/stock/receipts")
    public ResponseEntity<QuantityReceiptResponse> receiveQuantityStock(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody QuantityReceiptRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                inventoryStockService.receiveQuantityStock(actorId(jwt), request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Stock adjusted.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = StockItemResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Adjust quantity stock",
            description = """
                    PURPOSE:
                    Adjusts quantity stock.

                    WHAT THIS API DOES:
                    Validates the adjustment request and updates the stock item.

                    WHEN TO USE:
                    Use when correcting stock counts.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @PostMapping("/stock/adjustments")
    public ResponseEntity<StockItemResponse> adjustQuantityStock(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody StockAdjustmentRequest request) {
        return ResponseEntity.ok(inventoryStockService.adjustQuantityStock(actorId(jwt), request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Quantity stock transferred.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = StockTransferResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "WAREHOUSE_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Transfer quantity stock",
            description = """
                    PURPOSE:
                    Transfers quantity stock between locations.

                    WHAT THIS API DOES:
                    Validates the transfer request and moves stock.

                    WHEN TO USE:
                    Use when stock moves between warehouses or stores.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @PostMapping("/stock/transfers")
    public ResponseEntity<StockTransferResponse> transferQuantityStock(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody StockTransferRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                inventoryStockService.transferQuantityStock(actorId(jwt), request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Stock threshold updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = StockItemResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Update stock threshold",
            description = """
                    PURPOSE:
                    Updates the low-stock threshold for a stock item.

                    WHAT THIS API DOES:
                    Validates and updates the threshold.

                    WHEN TO USE:
                    Use when changing replenishment thresholds.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @PutMapping("/stock/thresholds")
    public ResponseEntity<StockItemResponse> updateStockThreshold(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ThresholdRequest request) {
        return ResponseEntity.ok(inventoryStockService.updateStockThreshold(actorId(jwt), request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Product configuration returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ProductConfigResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get product config",
            description = """
                    PURPOSE:
                    Returns the inventory configuration for a catalog product.

                    WHAT THIS API DOES:
                    Reads product-level inventory settings.

                    WHEN TO USE:
                    Use when viewing product inventory configuration.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @GetMapping("/stock/product-configs/{catalogProductId}")
    public ResponseEntity<ProductConfigResponse> getProductConfig(
            @PathVariable UUID catalogProductId) {
        return ResponseEntity.ok(inventoryStockService.getProductConfig(catalogProductId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Product configuration saved.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ProductConfigResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or CATALOG_PRODUCT_REQUIRED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs an inventory or refurbishment authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Configure product",
            description = """
                    PURPOSE:
                    Saves inventory configuration for a catalog product.

                    WHAT THIS API DOES:
                    Validates and stores product-level inventory settings.

                    WHEN TO USE:
                    Use when changing product inventory rules.

                    AUTHORIZATION:
                    Requires a valid bearer token with an inventory or refurbishment authority.
                    """)
    @PutMapping("/stock/product-configs/{catalogProductId}")
    public ResponseEntity<ProductConfigResponse> configureProduct(
            @PathVariable UUID catalogProductId,
            @Valid @RequestBody ProductConfigRequest request) {
        return ResponseEntity.ok(inventoryStockService.configureProduct(catalogProductId, request));
    }

    private UUID actorId(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}