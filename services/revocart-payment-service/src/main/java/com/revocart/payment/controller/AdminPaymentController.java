package com.revocart.payment.controller;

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

@RestController
@RequestMapping("/api/v1/admin/payments")
@PreAuthorize("hasRole('ADMIN')")
public class AdminPaymentController {

    private final PaymentService paymentService;

    public AdminPaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping
    public ResponseEntity<PaymentService.PageResponse<PaymentService.AdminPaymentRow>> list(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(paymentService.listAdminPayments(type, status, query, page, size));
    }

    @PostMapping("/{paymentId}/refunds")
    public ResponseEntity<PaymentService.RefundResponse> createRefund(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID paymentId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody PaymentService.CreateRefundRequest request) {
        PaymentService.CreateRefundRequest effective = new PaymentService.CreateRefundRequest(
                request.amount(), request.reason(),
                idempotencyKey == null || idempotencyKey.isBlank() ? request.idempotencyKey() : idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentService.createRefund(actor(jwt), paymentId, effective));
    }

    @GetMapping("/refunds")
    public ResponseEntity<PaymentService.PageResponse<PaymentService.RefundResponse>> listRefunds(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID paymentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(paymentService.listAdminRefunds(status, paymentId, page, size));
    }

    @PatchMapping("/refunds/{refundId}/status")
    public ResponseEntity<PaymentService.RefundResponse> updateRefundStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID refundId,
            @RequestBody PaymentService.UpdateRefundStatusRequest request) {
        return ResponseEntity.ok(paymentService.updateRefundStatus(actor(jwt), refundId, request));
    }

    @GetMapping("/audit")
    public ResponseEntity<List<PaymentService.PaymentAuditResponse>> audit(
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
