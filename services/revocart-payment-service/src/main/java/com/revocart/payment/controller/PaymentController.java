package com.revocart.payment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.payment.dto.request.CreatePaymentRequest;
import com.revocart.payment.dto.request.VerifyPaymentRequest;
import com.revocart.payment.dto.response.PageResponse;
import com.revocart.payment.dto.response.PurchasePaymentResponse;
import com.revocart.payment.dto.response.RefundResponse;
import com.revocart.payment.dto.response.SellingPaymentResponse;
import com.revocart.payment.exception.ErrorResponse;
import com.revocart.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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

@Tag(name = "04 - Payment", description = "Manages buyer purchase payments, refunds, and selling payouts.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Purchase payment page returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PageResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "List purchase payments",
            description = """
                    PURPOSE:
                    Returns a page of the authenticated buyer's purchase payments.

                    WHAT THIS API DOES:
                    Filters purchase payments by status.

                    WHEN TO USE:
                    Use when a buyer views payment history.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @GetMapping("/payments")
    public ResponseEntity<PageResponse<PurchasePaymentResponse>> listPurchase(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(paymentService.listPurchaseOwn(UUID.fromString(jwt.getSubject()),
                status, page, size));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Purchase payment returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PurchasePaymentResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "PAYMENT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Get purchase payment",
            description = """
                    PURPOSE:
                    Returns one purchase payment for the authenticated buyer.

                    WHAT THIS API DOES:
                    Loads the payment details after ownership checks.

                    WHEN TO USE:
                    Use when a buyer opens a payment.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @GetMapping("/payments/{id}")
    public ResponseEntity<PurchasePaymentResponse> getPurchase(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(paymentService.getPurchaseOwn(UUID.fromString(jwt.getSubject()), id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Purchase payment created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PurchasePaymentResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED or INVALID_PAYMENT_METHOD.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "IDEMPOTENCY_KEY_REUSED, ORDER_NOT_PAYABLE or ORDER_ALREADY_PAID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "PAYMENT_GATEWAY_ERROR or ORDER_SERVICE_ERROR.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "PAYMENT_GATEWAY_UNAVAILABLE, PAYMENT_GATEWAY_NOT_CONFIGURED or ORDER_SERVICE_UNAVAILABLE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Create purchase payment",
            description = """
                    PURPOSE:
                    Creates a purchase payment for an order.

                    WHAT THIS API DOES:
                    Validates the order and payment method, then creates the payment.

                    WHEN TO USE:
                    Use when a buyer starts payment for an order.

                    IMPORTANT BUSINESS RULES:
                    - The order must need payment.
                    - An Idempotency-Key header may be used to prevent duplicate payments.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @PostMapping("/payments")
    public ResponseEntity<PurchasePaymentResponse> createPurchase(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody CreatePaymentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentService.createPurchasePayment(UUID.fromString(jwt.getSubject()), request, idempotencyKey));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment verified.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PurchasePaymentResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, PAYMENT_ORDER_MISMATCH, PAYMENT_SIGNATURE_INVALID, PAYMENT_GATEWAY_ORDER_MISMATCH or PAYMENT_AMOUNT_MISMATCH.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "PAYMENT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "NOT_ONLINE_PAYMENT, PAYMENT_FAILED, PAYMENT_NOT_VERIFIABLE or PAYMENT_GATEWAY_MISMATCH.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Verify purchase payment",
            description = """
                    PURPOSE:
                    Verifies an online purchase payment.

                    WHAT THIS API DOES:
                    Validates the payment signature and amount, then confirms the payment.

                    WHEN TO USE:
                    Use after the payment gateway returns a successful payment.

                    IMPORTANT BUSINESS RULES:
                    - Cash-on-delivery payments do not need verification.
                    - Signature, amount, and order details are checked.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @PostMapping("/payments/{id}/verify")
    public ResponseEntity<PurchasePaymentResponse> verifyPurchase(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody VerifyPaymentRequest request) {
        return ResponseEntity.ok(paymentService.verifyPurchasePayment(UUID.fromString(jwt.getSubject()), id, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Refunds returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = RefundResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "PAYMENT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "List payment refunds",
            description = """
                    PURPOSE:
                    Returns refunds for a buyer purchase payment.

                    WHAT THIS API DOES:
                    Loads refunds after ownership checks.

                    WHEN TO USE:
                    Use when a buyer views refunds for a payment.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @GetMapping("/payments/{id}/refunds")
    public ResponseEntity<List<RefundResponse>> listRefunds(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        return ResponseEntity.ok(paymentService.listRefundsOwn(UUID.fromString(jwt.getSubject()), id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Selling payment page returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PageResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "List selling payments",
            description = """
                    PURPOSE:
                    Returns a page of the authenticated buyer's selling payments.

                    WHAT THIS API DOES:
                    Filters selling payments by request ID and status.

                    WHEN TO USE:
                    Use when a buyer views payouts for sold devices.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @GetMapping("/selling-payments")
    public ResponseEntity<PageResponse<SellingPaymentResponse>> listSelling(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) UUID requestId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(paymentService.listSellingOwn(UUID.fromString(jwt.getSubject()),
                requestId, status, page, size));
    }
}