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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "04 - Payment", description = "Manages Payment operations for this service.")
@RestController
@RequestMapping("/api/v1")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "List purchase")
    @GetMapping("/payments")
    public ResponseEntity<com.revocart.payment.dto.response.PageResponse<com.revocart.payment.dto.response.PurchasePaymentResponse>> listPurchase(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(paymentService.listPurchaseOwn(UUID.fromString(jwt.getSubject()),
                status, page, size));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Get purchase")
    @GetMapping("/payments/{id}")
    public ResponseEntity<com.revocart.payment.dto.response.PurchasePaymentResponse> getPurchase(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(paymentService.getPurchaseOwn(UUID.fromString(jwt.getSubject()), id));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Create purchase")
    @PostMapping("/payments")
    public ResponseEntity<com.revocart.payment.dto.response.PurchasePaymentResponse> createPurchase(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody com.revocart.payment.dto.request.CreatePaymentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentService.createPurchasePayment(UUID.fromString(jwt.getSubject()), request, idempotencyKey));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Verify purchase")
    @PostMapping("/payments/{id}/verify")
    public ResponseEntity<com.revocart.payment.dto.response.PurchasePaymentResponse> verifyPurchase(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody com.revocart.payment.dto.request.VerifyPaymentRequest request) {
        return ResponseEntity.ok(paymentService.verifyPurchasePayment(UUID.fromString(jwt.getSubject()), id, request));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "List refunds")
    @GetMapping("/payments/{id}/refunds")
    public ResponseEntity<List<com.revocart.payment.dto.response.RefundResponse>> listRefunds(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(paymentService.listRefundsOwn(UUID.fromString(jwt.getSubject()), id));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "List selling")
    @GetMapping("/selling-payments")
    public ResponseEntity<com.revocart.payment.dto.response.PageResponse<com.revocart.payment.dto.response.SellingPaymentResponse>> listSelling(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) UUID requestId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(paymentService.listSellingOwn(UUID.fromString(jwt.getSubject()),
                requestId, status, page, size));
    }
}
