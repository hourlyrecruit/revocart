package com.revocart.inventoryrefurb.controller;
import io.swagger.v3.oas.annotations.Operation;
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
import com.revocart.inventoryrefurb.service.InventoryService;
import com.revocart.inventoryrefurb.service.InventoryStockService;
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

@Tag(name = "01 - Admin Inventory", description = "Manages Admin Inventory operations for this service.")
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

    @Operation(summary = "List devices")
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

    @Operation(summary = "Get device")
    @GetMapping("/devices/{id}")
    public ResponseEntity<DeviceDetail> getDevice(@PathVariable UUID id) {
        return ResponseEntity.ok(inventoryService.getDevice(id));
    }

    @Operation(summary = "Stats")
    @GetMapping("/stats")
    public ResponseEntity<InventoryStatsResponse> stats() {
        return ResponseEntity.ok(inventoryService.stats());
    }

    @Operation(summary = "Create supplier stock")
    @PostMapping("/supplier-stock")
    public ResponseEntity<SupplierReceiptResponse> createSupplierStock(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SupplierStockRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                inventoryService.createSupplierStock(actorId(jwt), request));
    }

    @Operation(summary = "Inspect device")
    @PostMapping("/devices/{id}/inspection")
    public ResponseEntity<DeviceDetail> inspectDevice(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody InspectionRequest request) {
        return ResponseEntity.ok(inventoryService.inspectDevice(actorId(jwt), id, request));
    }

    @Operation(summary = "Record quality check")
    @PostMapping("/devices/{id}/quality-checks")
    public ResponseEntity<DeviceDetail> recordQualityCheck(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody QualityCheckRequest request) {
        return ResponseEntity.ok(inventoryService.recordQualityCheck(actorId(jwt), id, request));
    }

    @Operation(summary = "Start refurbishment")
    @PostMapping("/devices/{id}/refurbishment/start")
    public ResponseEntity<DeviceDetail> startRefurbishment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody RefurbishmentStartRequest request) {
        return ResponseEntity.ok(inventoryService.startRefurbishment(actorId(jwt), id, request));
    }

    @Operation(summary = "Complete refurbishment")
    @PostMapping("/devices/{id}/refurbishment/complete")
    public ResponseEntity<DeviceDetail> completeRefurbishment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) RefurbishmentCompleteRequest request) {
        return ResponseEntity.ok(inventoryService.completeRefurbishment(actorId(jwt), id, request));
    }

    @Operation(summary = "Approve for availability")
    @PostMapping("/devices/{id}/approve")
    public ResponseEntity<DeviceDetail> approveForAvailability(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) ApproveRequest request) {
        return ResponseEntity.ok(inventoryService.approveForAvailability(actorId(jwt), id, request));
    }

    @Operation(summary = "Scrap device")
    @PostMapping("/devices/{id}/scrap")
    public ResponseEntity<DeviceDetail> scrapDevice(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody ScrapRequest request) {
        return ResponseEntity.ok(inventoryService.scrapDevice(actorId(jwt), id, request));
    }

    @Operation(summary = "Move device")
    @PostMapping("/devices/{id}/move")
    public ResponseEntity<DeviceDetail> moveDevice(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody MoveRequest request) {
        return ResponseEntity.ok(inventoryService.moveDevice(actorId(jwt), id, request));
    }

    @Operation(summary = "List warehouses")
    @GetMapping("/warehouses")
    public ResponseEntity<List<WarehouseResponse>> listWarehouses() {
        return ResponseEntity.ok(inventoryService.listWarehouses());
    }

    @Operation(summary = "Create warehouse")
    @PostMapping("/warehouses")
    public ResponseEntity<WarehouseResponse> createWarehouse(
            @Valid @RequestBody WarehouseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(inventoryService.createWarehouse(request));
    }

    @Operation(summary = "Map store location")
    @PostMapping("/warehouses/{id}/store-mapping")
    public ResponseEntity<WarehouseResponse> mapStoreLocation(
            @PathVariable UUID id,
            @RequestBody StoreMappingRequest request) {
        return ResponseEntity.ok(inventoryService.mapStoreLocation(id, request.storeId()));
    }

    // ---------------------------------------------------------------- Quantity stock

    @Operation(summary = "List stock")
    @GetMapping("/stock")
    public ResponseEntity<List<StockItemResponse>> listStock(
            @RequestParam(required = false) UUID catalogProductId,
            @RequestParam(required = false) UUID warehouseId,
            @RequestParam(required = false) UUID storeId) {
        return ResponseEntity.ok(inventoryStockService.listStock(catalogProductId, warehouseId, storeId));
    }

    @Operation(summary = "Low stock")
    @GetMapping("/stock/low-stock")
    public ResponseEntity<List<StockItemResponse>> lowStock(
            @RequestParam(required = false) UUID storeId) {
        return ResponseEntity.ok(inventoryStockService.lowStock(storeId));
    }

    @Operation(summary = "Receive quantity stock")
    @PostMapping("/stock/receipts")
    public ResponseEntity<QuantityReceiptResponse> receiveQuantityStock(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody QuantityReceiptRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                inventoryStockService.receiveQuantityStock(actorId(jwt), request));
    }

    @Operation(summary = "Adjust quantity stock")
    @PostMapping("/stock/adjustments")
    public ResponseEntity<StockItemResponse> adjustQuantityStock(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody StockAdjustmentRequest request) {
        return ResponseEntity.ok(inventoryStockService.adjustQuantityStock(actorId(jwt), request));
    }

    @Operation(summary = "Transfer quantity stock")
    @PostMapping("/stock/transfers")
    public ResponseEntity<StockTransferResponse> transferQuantityStock(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody StockTransferRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                inventoryStockService.transferQuantityStock(actorId(jwt), request));
    }

    @Operation(summary = "Update stock threshold")
    @PutMapping("/stock/thresholds")
    public ResponseEntity<StockItemResponse> updateStockThreshold(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ThresholdRequest request) {
        return ResponseEntity.ok(inventoryStockService.updateStockThreshold(actorId(jwt), request));
    }

    @Operation(summary = "Get product config")
    @GetMapping("/stock/product-configs/{catalogProductId}")
    public ResponseEntity<ProductConfigResponse> getProductConfig(
            @PathVariable UUID catalogProductId) {
        return ResponseEntity.ok(inventoryStockService.getProductConfig(catalogProductId));
    }

    @Operation(summary = "Configure product")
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
