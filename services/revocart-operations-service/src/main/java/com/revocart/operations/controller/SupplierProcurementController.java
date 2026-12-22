package com.revocart.operations.controller;
import io.swagger.v3.oas.annotations.Operation;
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
import com.revocart.operations.service.SupplierProcurementService;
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

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List suppliers")
    @GetMapping("/api/v1/admin/suppliers")
    public ResponseEntity<List<SupplierResponse>> listSuppliers(
            @RequestParam(required = false) String query) {
        return ResponseEntity.ok(service.listSuppliers(query));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Create supplier")
    @PostMapping("/api/v1/admin/suppliers")
    public ResponseEntity<SupplierResponse> createSupplier(
            @AuthenticationPrincipal Jwt jwt, @RequestBody SupplierRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createSupplier(actor(jwt), request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Get supplier")
    @GetMapping("/api/v1/admin/suppliers/{id}")
    public ResponseEntity<SupplierResponse> getSupplier(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getSupplier(id));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Update supplier")
    @PutMapping("/api/v1/admin/suppliers/{id}")
    public ResponseEntity<SupplierResponse> updateSupplier(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody SupplierRequest request) {
        return ResponseEntity.ok(service.updateSupplier(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Set supplier active")
    @PatchMapping("/api/v1/admin/suppliers/{id}/active")
    public ResponseEntity<SupplierResponse> setSupplierActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setSupplierActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @GetMapping("/api/v1/admin/suppliers/{id}/history")
    public ResponseEntity<Map<String, Object>> supplierHistory(@PathVariable UUID id) {
        return ResponseEntity.ok(service.supplierHistory(id));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @GetMapping("/api/v1/admin/purchase-orders")
    public ResponseEntity<Map<String, Object>> listPurchaseOrders(
            @RequestParam(required = false) UUID supplierId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID poId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listPurchaseOrders(supplierId, status, poId, page, size));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Create purchase order")
    @PostMapping("/api/v1/admin/purchase-orders")
    public ResponseEntity<PurchaseOrderResponse> createPurchaseOrder(
            @AuthenticationPrincipal Jwt jwt, @RequestBody PurchaseOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createPurchaseOrder(actor(jwt), request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Get purchase order")
    @GetMapping("/api/v1/admin/purchase-orders/{id}")
    public ResponseEntity<PurchaseOrderResponse> getPurchaseOrder(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getPurchaseOrder(id));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Approve")
    @PostMapping("/api/v1/admin/purchase-orders/{id}/approve")
    public ResponseEntity<PurchaseOrderResponse> approve(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok(service.approvePurchaseOrder(actor(jwt), id));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Cancel")
    @PostMapping("/api/v1/admin/purchase-orders/{id}/cancel")
    public ResponseEntity<PurchaseOrderResponse> cancel(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok(service.cancelPurchaseOrder(actor(jwt), id));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Receive")
    @PostMapping("/api/v1/admin/purchase-orders/{id}/receipts")
    public ResponseEntity<ReceiptResponse> receive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody ReceiveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.receivePurchaseOrder(actor(jwt), id, request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List receipts")
    @GetMapping("/api/v1/admin/purchase-orders/{id}/receipts")
    public ResponseEntity<List<ReceiptResponse>> listReceipts(@PathVariable UUID id) {
        return ResponseEntity.ok(service.listReceipts(id));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Get receipt")
    @GetMapping("/api/v1/admin/purchase-order-receipts/{receiptId}")
    public ResponseEntity<ReceiptResponse> getReceipt(@PathVariable UUID receiptId) {
        return ResponseEntity.ok(service.getReceipt(receiptId));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "List payments")
    @GetMapping("/api/v1/admin/supplier-payments")
    public ResponseEntity<List<SupplierPaymentResponse>> listPayments(
            @RequestParam(required = false) UUID supplierId,
            @RequestParam(required = false) UUID purchaseOrderId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(service.listSupplierPayments(supplierId, purchaseOrderId, status));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Record payment")
    @PostMapping("/api/v1/admin/supplier-payments")
    public ResponseEntity<SupplierPaymentResponse> recordPayment(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody SupplierPaymentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.recordSupplierPayment(actor(jwt), request));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @Operation(summary = "Reconcile payment")
    @PostMapping("/api/v1/admin/supplier-payments/{id}/reconcile")
    public ResponseEntity<SupplierPaymentResponse> reconcilePayment(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        boolean reconcile = body == null || !Boolean.FALSE.equals(body.get("reconciled"));
        return ResponseEntity.ok(service.reconcileSupplierPayment(actor(jwt), id, reconcile));
    }

    @PreAuthorize("hasAnyAuthority('STORE_MANAGE', 'WORKFORCE_MANAGE', 'WORKFORCE_SCHEDULE', 'REPAIR_ASSIGN', 'REPAIR_DIAGNOSE', 'REPAIR_QC')")
    @GetMapping("/api/v1/admin/procurement/reports")
    public ResponseEntity<Map<String, Object>> report(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) UUID supplierId) {
        return ResponseEntity.ok(service.report(from, to, supplierId));
    }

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
