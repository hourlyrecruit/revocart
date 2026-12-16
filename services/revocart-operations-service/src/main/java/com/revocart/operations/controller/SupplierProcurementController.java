package com.revocart.operations.controller;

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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class SupplierProcurementController {

    private final SupplierProcurementService service;
    private final String internalToken;

    public SupplierProcurementController(SupplierProcurementService service,
                                         @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.service = service;
        this.internalToken = internalToken;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/suppliers")
    public ResponseEntity<List<SupplierProcurementService.SupplierResponse>> listSuppliers(
            @RequestParam(required = false) String query) {
        return ResponseEntity.ok(service.listSuppliers(query));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/suppliers")
    public ResponseEntity<SupplierProcurementService.SupplierResponse> createSupplier(
            @AuthenticationPrincipal Jwt jwt, @RequestBody SupplierProcurementService.SupplierRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createSupplier(actor(jwt), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/suppliers/{id}")
    public ResponseEntity<SupplierProcurementService.SupplierResponse> getSupplier(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getSupplier(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/api/v1/admin/suppliers/{id}")
    public ResponseEntity<SupplierProcurementService.SupplierResponse> updateSupplier(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody SupplierProcurementService.SupplierRequest request) {
        return ResponseEntity.ok(service.updateSupplier(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/api/v1/admin/suppliers/{id}/active")
    public ResponseEntity<SupplierProcurementService.SupplierResponse> setSupplierActive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(service.setSupplierActive(actor(jwt), id, Boolean.TRUE.equals(body.get("active"))));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/suppliers/{id}/history")
    public ResponseEntity<Map<String, Object>> supplierHistory(@PathVariable UUID id) {
        return ResponseEntity.ok(service.supplierHistory(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/purchase-orders")
    public ResponseEntity<Map<String, Object>> listPurchaseOrders(
            @RequestParam(required = false) UUID supplierId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID poId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.listPurchaseOrders(supplierId, status, poId, page, size));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/purchase-orders")
    public ResponseEntity<SupplierProcurementService.PurchaseOrderResponse> createPurchaseOrder(
            @AuthenticationPrincipal Jwt jwt, @RequestBody SupplierProcurementService.PurchaseOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createPurchaseOrder(actor(jwt), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/purchase-orders/{id}")
    public ResponseEntity<SupplierProcurementService.PurchaseOrderResponse> getPurchaseOrder(@PathVariable UUID id) {
        return ResponseEntity.ok(service.getPurchaseOrder(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/purchase-orders/{id}/approve")
    public ResponseEntity<SupplierProcurementService.PurchaseOrderResponse> approve(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok(service.approvePurchaseOrder(actor(jwt), id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/purchase-orders/{id}/cancel")
    public ResponseEntity<SupplierProcurementService.PurchaseOrderResponse> cancel(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok(service.cancelPurchaseOrder(actor(jwt), id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/purchase-orders/{id}/receipts")
    public ResponseEntity<SupplierProcurementService.ReceiptResponse> receive(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody SupplierProcurementService.ReceiveRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.receivePurchaseOrder(actor(jwt), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/purchase-orders/{id}/receipts")
    public ResponseEntity<List<SupplierProcurementService.ReceiptResponse>> listReceipts(@PathVariable UUID id) {
        return ResponseEntity.ok(service.listReceipts(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/purchase-order-receipts/{receiptId}")
    public ResponseEntity<SupplierProcurementService.ReceiptResponse> getReceipt(@PathVariable UUID receiptId) {
        return ResponseEntity.ok(service.getReceipt(receiptId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/api/v1/admin/supplier-payments")
    public ResponseEntity<List<SupplierProcurementService.SupplierPaymentResponse>> listPayments(
            @RequestParam(required = false) UUID supplierId,
            @RequestParam(required = false) UUID purchaseOrderId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(service.listSupplierPayments(supplierId, purchaseOrderId, status));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/supplier-payments")
    public ResponseEntity<SupplierProcurementService.SupplierPaymentResponse> recordPayment(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody SupplierProcurementService.SupplierPaymentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.recordSupplierPayment(actor(jwt), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/api/v1/admin/supplier-payments/{id}/reconcile")
    public ResponseEntity<SupplierProcurementService.SupplierPaymentResponse> reconcilePayment(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        boolean reconcile = body == null || !Boolean.FALSE.equals(body.get("reconciled"));
        return ResponseEntity.ok(service.reconcileSupplierPayment(actor(jwt), id, reconcile));
    }

    @PreAuthorize("hasRole('ADMIN')")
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
