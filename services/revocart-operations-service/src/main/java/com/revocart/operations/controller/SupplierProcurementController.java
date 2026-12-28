package com.revocart.operations.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.request.PurchaseOrderRequest;
import com.revocart.operations.dto.request.ReceiveRequest;
import com.revocart.operations.dto.request.SupplierPaymentRequest;
import com.revocart.operations.dto.request.SupplierRequest;
import com.revocart.operations.dto.response.PurchaseOrderResponse;
import com.revocart.operations.dto.response.ReceiptResponse;
import com.revocart.operations.dto.response.SupplierPaymentResponse;
import com.revocart.operations.dto.response.SupplierResponse;
import com.revocart.operations.exception.ApiException;
import com.revocart.operations.exception.ErrorResponse;
import com.revocart.operations.service.SupplierProcurementService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Tag(name = "13 - Supplier Procurement", description = "Manages Supplier Procurement operations for this service.")
@RestController
public class SupplierProcurementController {

    private final SupplierProcurementService service;
    private final String internalToken;

    public SupplierProcurementController(SupplierProcurementService service,
                                         @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.service = service;
        this.internalToken = internalToken;
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Suppliers returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = SupplierResponse.class))))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List suppliers", description = "PURPOSE: Lists suppliers. WHAT: Filters by query text. WHEN: When staff reviews suppliers. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/suppliers")
    public ResponseEntity<List<SupplierResponse>> listSuppliers(
            @RequestParam(required = false) String query) {
        return ResponseEntity.ok(service.listSuppliers(query));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Supplier created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = SupplierResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Create supplier", description = "PURPOSE: Creates a supplier. WHAT: Validates and stores the supplier. WHEN: When adding a supplier. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/suppliers")
    public ResponseEntity<SupplierResponse> createSupplier(
            @AuthenticationPrincipal Jwt jwt, @RequestBody SupplierRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createSupplier(actor(jwt), request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Supplier returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = SupplierResponse.class))),
            @ApiResponse(responseCode = "404", description = "Supplier not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Get supplier", description = "PURPOSE: Gets one supplier. WHAT: Loads the supplier by ID. WHEN: When viewing a supplier. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/suppliers/{id}")
    public ResponseEntity<SupplierResponse> getSupplier(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getSupplier(id));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Supplier updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = SupplierResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Supplier not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Update supplier", description = "PURPOSE: Updates a supplier. WHAT: Validates and saves the supplier. WHEN: When editing a supplier. AUTHORIZATION: Bearer token with an operations authority.")
    @PutMapping("/api/v1/admin/suppliers/{id}")
    public ResponseEntity<SupplierResponse> updateSupplier(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody SupplierRequest request) {
        return ResponseEntity.ok(service.updateSupplier(actor(jwt), id, request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Supplier active state updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = SupplierResponse.class))),
            @ApiResponse(responseCode = "404", description = "Supplier not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set supplier active", description = "PURPOSE: Activates or deactivates a supplier. WHAT: Updates the active flag. WHEN: When enabling or disabling a supplier. AUTHORIZATION: Bearer token with an operations authority.")
    @PatchMapping("/api/v1/admin/suppliers/{id}/active")
    public ResponseEntity<SupplierResponse> setSupplierActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setSupplierActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Supplier history returned."),
            @ApiResponse(responseCode = "404", description = "Supplier not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Supplier history", description = "PURPOSE: Gets supplier history. WHAT: Returns orders and payments for the supplier. WHEN: When reviewing supplier activity. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/suppliers/{id}/history")
    public ResponseEntity<Map<String, Object>> supplierHistory(@PathVariable UUID id) {
        return ResponseEntity.ok(service.supplierHistory(id));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Purchase orders returned."),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List purchase orders", description = "PURPOSE: Lists purchase orders. WHAT: Filters by supplier, status, and PO ID. WHEN: When staff reviews purchase orders. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/purchase-orders")
    public ResponseEntity<Map<String, Object>> listPurchaseOrders(
            @RequestParam(required = false) UUID supplierId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID poId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listPurchaseOrders(supplierId, status, poId, page, size));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Purchase order created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PurchaseOrderResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Create purchase order", description = "PURPOSE: Creates a purchase order. WHAT: Validates and stores the order. WHEN: When ordering from a supplier. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/purchase-orders")
    public ResponseEntity<PurchaseOrderResponse> createPurchaseOrder(
            @AuthenticationPrincipal Jwt jwt, @RequestBody PurchaseOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createPurchaseOrder(actor(jwt), request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Purchase order returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PurchaseOrderResponse.class))),
            @ApiResponse(responseCode = "404", description = "Purchase order not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Get purchase order", description = "PURPOSE: Gets one purchase order. WHAT: Loads the order by ID. WHEN: When viewing a purchase order. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/purchase-orders/{id}")
    public ResponseEntity<PurchaseOrderResponse> getPurchaseOrder(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getPurchaseOrder(id));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Purchase order approved.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PurchaseOrderResponse.class))),
            @ApiResponse(responseCode = "404", description = "Purchase order not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Purchase order cannot be approved.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Approve", description = "PURPOSE: Approves a purchase order. WHAT: Moves the order to approved state. WHEN: When staff approves an order. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/purchase-orders/{id}/approve")
    public ResponseEntity<PurchaseOrderResponse> approve(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok(service.approvePurchaseOrder(actor(jwt), id));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Purchase order cancelled.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PurchaseOrderResponse.class))),
            @ApiResponse(responseCode = "404", description = "Purchase order not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "Purchase order cannot be cancelled.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Cancel", description = "PURPOSE: Cancels a purchase order. WHAT: Moves the order to cancelled state. WHEN: When staff cancels an order. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/purchase-orders/{id}/cancel")
    public ResponseEntity<PurchaseOrderResponse> cancel(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok(service.cancelPurchaseOrder(actor(jwt), id));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Receipt recorded.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ReceiptResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Purchase order not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Receive", description = "PURPOSE: Receives items for a purchase order. WHAT: Records the receipt and quantities. WHEN: When stock arrives. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/purchase-orders/{id}/receipts")
    public ResponseEntity<ReceiptResponse> receive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody ReceiveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.receivePurchaseOrder(actor(jwt), id, request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Receipts returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = ReceiptResponse.class))))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List receipts", description = "PURPOSE: Lists receipts for a purchase order. WHAT: Returns the receipt records. WHEN: When reviewing order receipts. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/purchase-orders/{id}/receipts")
    public ResponseEntity<List<ReceiptResponse>> listReceipts(@PathVariable UUID id) {
        return ResponseEntity.ok(service.listReceipts(id));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Receipt returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ReceiptResponse.class))),
            @ApiResponse(responseCode = "404", description = "Receipt not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Get receipt", description = "PURPOSE: Gets one receipt. WHAT: Loads the receipt by ID. WHEN: When viewing a receipt. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/purchase-order-receipts/{receiptId}")
    public ResponseEntity<ReceiptResponse> getReceipt(@PathVariable UUID receiptId) {
        return ResponseEntity.ok(service.getReceipt(receiptId));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Supplier payments returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = SupplierPaymentResponse.class))))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List payments", description = "PURPOSE: Lists supplier payments. WHAT: Filters by supplier, order, and status. WHEN: When reviewing payables. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/supplier-payments")
    public ResponseEntity<List<SupplierPaymentResponse>> listPayments(
            @RequestParam(required = false) UUID supplierId,
            @RequestParam(required = false) UUID purchaseOrderId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(service.listSupplierPayments(supplierId, purchaseOrderId, status));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Supplier payment recorded.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = SupplierPaymentResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Record payment", description = "PURPOSE: Records a supplier payment. WHAT: Validates and stores the payment. WHEN: When paying a supplier. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/supplier-payments")
    public ResponseEntity<SupplierPaymentResponse> recordPayment(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody SupplierPaymentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.recordSupplierPayment(actor(jwt), request));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Supplier payment reconciled.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = SupplierPaymentResponse.class))),
            @ApiResponse(responseCode = "404", description = "Supplier payment not found.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Reconcile payment", description = "PURPOSE: Reconciles a supplier payment. WHAT: Sets the reconciliation flag. WHEN: When finance verifies a payment. AUTHORIZATION: Bearer token with an operations authority.")
    @PostMapping("/api/v1/admin/supplier-payments/{id}/reconcile")
    public ResponseEntity<SupplierPaymentResponse> reconcilePayment(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        boolean reconcile = body == null || !Boolean.FALSE.equals(body.get("reconciled"));
        return ResponseEntity.ok(service.reconcileSupplierPayment(actor(jwt), id, reconcile));
    }

    @SecurityRequirement(name = "bearerAuth")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Procurement report returned."),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Procurement report", description = "PURPOSE: Builds a procurement report. WHAT: Aggregates orders, receipts, and payments. WHEN: When reviewing procurement metrics. AUTHORIZATION: Bearer token with an operations authority.")
    @GetMapping("/api/v1/admin/procurement/reports")
    public ResponseEntity<Map<String, Object>> report(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) UUID supplierId) {
        return ResponseEntity.ok(service.report(from, to, supplierId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Internal procurement stats returned."),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Internal procurement stats", description = "PURPOSE: Provides procurement stats to internal services. WHAT: Returns overall procurement totals. WHEN: When an internal service needs stats. AUTHORIZATION: Requires the X-Internal-Token header.")
    @GetMapping("/internal/v1/procurement/stats")
    public ResponseEntity<Map<String, Object>> internalStats(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verify(token);
        return ResponseEntity.ok(service.report(null, null, null));
    }

    private void verify(String providedToken) {
        if (providedToken == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8), providedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID", "Internal service token is invalid.");
        }
    }

    private UUID actor(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
