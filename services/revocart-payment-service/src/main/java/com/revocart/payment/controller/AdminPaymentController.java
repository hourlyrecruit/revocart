package com.revocart.payment.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.payment.service.PaymentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Tag(name = "01 - Admin Payment", description = "Manages Admin Payment operations for this service.")
@RestController
@RequestMapping("/api/v1/admin/payments")
@PreAuthorize("hasAnyAuthority('PAYMENT_READ', 'PAYMENT_REFUND', 'PAYMENT_RECONCILE', 'PAYOUT_EXECUTE')")
public class AdminPaymentController {

    private final PaymentService paymentService;

    public AdminPaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @Operation(summary = "List")
    @GetMapping
    public ResponseEntity<com.revocart.payment.dto.response.PageResponse<com.revocart.payment.dto.response.AdminPaymentRow>> list(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(paymentService.listAdminPayments(type, status, query, page, size));
    }

    @Operation(summary = "Create refund")
    @PostMapping("/{paymentId}/refunds")
    public ResponseEntity<com.revocart.payment.dto.response.RefundResponse> createRefund(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID paymentId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody com.revocart.payment.dto.request.CreateRefundRequest request) {
        com.revocart.payment.dto.request.CreateRefundRequest effective = new com.revocart.payment.dto.request.CreateRefundRequest(
                request.amount(), request.reason(),
                idempotencyKey == null || idempotencyKey.isBlank() ? request.idempotencyKey() : idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentService.createRefund(actor(jwt), paymentId, effective));
    }

    @Operation(summary = "List refunds")
    @GetMapping("/refunds")
    public ResponseEntity<com.revocart.payment.dto.response.PageResponse<com.revocart.payment.dto.response.RefundResponse>> listRefunds(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID paymentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(paymentService.listAdminRefunds(status, paymentId, page, size));
    }

    @Operation(summary = "Update refund status")
    @PatchMapping("/refunds/{refundId}/status")
    public ResponseEntity<com.revocart.payment.dto.response.RefundResponse> updateRefundStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID refundId,
            @RequestBody com.revocart.payment.dto.request.UpdateRefundStatusRequest request) {
        return ResponseEntity.ok(paymentService.updateRefundStatus(actor(jwt), refundId, request));
    }

    @Operation(summary = "Audit")
    @GetMapping("/audit")
    public ResponseEntity<List<com.revocart.payment.dto.response.PaymentAuditResponse>> audit(
            @RequestParam(required = false) UUID paymentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(paymentService.listAudit(paymentId, page, size));
    }

    @GetMapping("/reconciliation")
    public ResponseEntity<Map<String, Object>> reconciliation(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        return ResponseEntity.ok(paymentService.reconciliation(from, to));
    }

    private UUID actor(Jwt jwt) {
        try {
            return UUID.fromString(jwt.getSubject());
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
