package com.revocart.payment.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.payment.exception.ApiException;
import com.revocart.payment.service.PaymentService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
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

@Tag(name = "02 - Internal Payment", description = "Manages Internal Payment operations for this service.")
@RestController
@RequestMapping("/internal/v1")
public class InternalPaymentController {

    private final PaymentService paymentService;
    private final String internalToken;

    public InternalPaymentController(PaymentService paymentService,
                                     @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.paymentService = paymentService;
        this.internalToken = internalToken;
    }

    @GetMapping("/payments/stats")
    public ResponseEntity<Map<String, Object>> stats(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verify(token);
        return ResponseEntity.ok(paymentService.stats());
    }

    @GetMapping("/payments/order-status")
    public ResponseEntity<Map<String, Object>> paymentStatusByOrder(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestParam UUID orderId) {
        verify(token);
        return ResponseEntity.ok(paymentService.getPaymentStatusByOrder(orderId));
    }

    @Operation(summary = "Record selling payment")
    @PostMapping("/selling-payments")
    public ResponseEntity<com.revocart.payment.dto.response.SellingPaymentResponse> recordSellingPayment(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestBody com.revocart.payment.dto.request.SellingPaymentRecordRequest request) {
        verify(token);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentService.recordSellingPaymentInternal(request));
    }

    @Operation(summary = "List selling payments")
    @GetMapping("/selling-payments")
    public ResponseEntity<List<com.revocart.payment.dto.response.SellingPaymentResponse>> listSellingPayments(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestParam UUID requestId) {
        verify(token);
        return ResponseEntity.ok(paymentService.listSellingForRequestInternal(requestId));
    }

    private void verify(String providedToken) {
        if (providedToken == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8),
                providedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID", "Internal service token is invalid.");
        }
    }
}
