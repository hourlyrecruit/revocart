package com.revocart.payment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.payment.dto.request.InternalRefundRequest;
import com.revocart.payment.dto.response.RefundResponse;
import com.revocart.payment.exception.ApiException;
import com.revocart.payment.exception.ErrorResponse;
import com.revocart.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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

@Tag(name = "03 - Internal Refund", description = "Manages internal refund creation.")
@RestController
@RequestMapping("/internal/v1/payments/refunds")
public class InternalRefundController {

    private final PaymentService paymentService;
    private final String internalToken;

    public InternalRefundController(PaymentService paymentService,
                                    @Value("${revocart.internal.token:}") String internalToken) {
        this.paymentService = paymentService;
        this.internalToken = internalToken;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Refund created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = RefundResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "PAYMENT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "PAYMENT_NOT_REFUNDABLE or REFUND_EXCEEDS_BALANCE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "PAYMENT_GATEWAY_ERROR.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "PAYMENT_GATEWAY_UNAVAILABLE or PAYMENT_GATEWAY_NOT_CONFIGURED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Create refund",
            description = """
                    PURPOSE:
                    Creates a refund for internal callers.

                    WHAT THIS API DOES:
                    Validates the refund request and payment balance, then creates the refund.

                    WHEN TO USE:
                    Use when an internal service requests a refund.

                    IMPORTANT BUSINESS RULES:
                    - The payment must be refundable.
                    - The refund cannot exceed the remaining balance.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @PostMapping
    public ResponseEntity<RefundResponse> createRefund(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestBody InternalRefundRequest request) {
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