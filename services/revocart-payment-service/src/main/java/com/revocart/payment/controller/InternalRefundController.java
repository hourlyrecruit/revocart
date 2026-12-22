package com.revocart.payment.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.payment.exception.ApiException;
import com.revocart.payment.service.PaymentService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Tag(name = "03 - Internal Refund", description = "Manages Internal Refund operations for this service.")
@RestController
@RequestMapping("/internal/v1/payments/refunds")
public class InternalRefundController {

    private final PaymentService paymentService;
    private final String internalToken;

    public InternalRefundController(PaymentService paymentService,
                                    @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.paymentService = paymentService;
        this.internalToken = internalToken;
    }

    @Operation(summary = "Create refund")
    @PostMapping
    public ResponseEntity<com.revocart.payment.dto.response.RefundResponse> createRefund(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestBody com.revocart.payment.dto.request.InternalRefundRequest request) {
        verify(token);
        return ResponseEntity.status(HttpStatus.CREATED).body(paymentService.createRefundInternal(request));
    }

    private void verify(String providedToken) {
        if (providedToken == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8),
                providedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID", "Internal service token is invalid.");
        }
    }
}
