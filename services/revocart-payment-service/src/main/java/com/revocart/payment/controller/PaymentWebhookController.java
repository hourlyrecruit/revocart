package com.revocart.payment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.payment.exception.ErrorResponse;
import com.revocart.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "05 - Payment Webhook", description = "Manages payment gateway webhook events.")
@RestController
@RequestMapping("/api/v1/webhooks/payments")
public class PaymentWebhookController {

    private final PaymentService paymentService;

    public PaymentWebhookController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Webhook processed, ignored, or detected as a duplicate.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "400", description = "WEBHOOK_EVENT_ID_MISSING or WEBHOOK_EVENT_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "WEBHOOK_SIGNATURE_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "PAYMENT_WEBHOOK_NOT_CONFIGURED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Handle Razorpay webhook",
            description = """
                    PURPOSE:
                    Receives and processes Razorpay webhook events.

                    WHAT THIS API DOES:
                    Verifies the webhook signature, records the event, and processes payment updates.

                    WHEN TO USE:
                    Use only from the Razorpay webhook configuration.

                    IMPORTANT BUSINESS RULES:
                    - The signature must be valid.
                    - Duplicate events are detected and ignored.

                    AUTHORIZATION:
                    Public endpoint; protected by the webhook signature.
                    """)
    @PostMapping("/razorpay")
    public ResponseEntity<Map<String, Object>> razorpay(
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestBody String rawBody) {
        return ResponseEntity.ok(paymentService.handleRazorpayWebhook(rawBody, signature));
    }
}