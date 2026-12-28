package com.revocart.payment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.payment.dto.request.CreateRefundRequest;
import com.revocart.payment.dto.request.UpdateRefundStatusRequest;
import com.revocart.payment.dto.response.AdminPaymentRow;
import com.revocart.payment.dto.response.PageResponse;
import com.revocart.payment.dto.response.PaymentAuditResponse;
import com.revocart.payment.dto.response.RefundResponse;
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

@Tag(name = "01 - Admin Payment", description = "Manages payment administration, refunds, audit, and reconciliation.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/admin/payments")
@PreAuthorize("hasAnyAuthority('PAYMENT_READ', 'PAYMENT_REFUND', 'PAYMENT_RECONCILE', 'PAYOUT_EXECUTE')")
public class AdminPaymentController {

    private final PaymentService paymentService;

    public AdminPaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment page returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PageResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a payment administration authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List payments",
            description = """
                    PURPOSE:
                    Returns a page of payments for administration.

                    WHAT THIS API DOES:
                    Filters payments by type, status, and query text.

                    WHEN TO USE:
                    Use when reviewing payments in administration.

                    AUTHORIZATION:
                    Requires a valid bearer token with PAYMENT_READ, PAYMENT_REFUND, PAYMENT_RECONCILE or PAYOUT_EXECUTE.
                    """)
    @GetMapping
    public ResponseEntity<PageResponse<AdminPaymentRow>> list(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(paymentService.listAdminPayments(type, status, query, page, size));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Refund created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = RefundResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a payment administration authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "PAYMENT_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "PAYMENT_NOT_REFUNDABLE, REFUND_EXCEEDS_BALANCE or IDEMPOTENCY_KEY_REUSED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "502", description = "PAYMENT_GATEWAY_ERROR.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "PAYMENT_GATEWAY_UNAVAILABLE or PAYMENT_GATEWAY_NOT_CONFIGURED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Create refund",
            description = """
                    PURPOSE:
                    Creates a refund for a payment.

                    WHAT THIS API DOES:
                    Validates the refund request and payment balance, then creates the refund.

                    WHEN TO USE:
                    Use when an administrator refunds a payment.

                    IMPORTANT BUSINESS RULES:
                    - The payment must be refundable.
                    - The refund cannot exceed the remaining balance.
                    - An Idempotency-Key header may be used to prevent duplicate refunds.

                    AUTHORIZATION:
                    Requires a valid bearer token with a payment administration authority.
                    """)
    @PostMapping("/{paymentId}/refunds")
    public ResponseEntity<RefundResponse> createRefund(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID paymentId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody CreateRefundRequest request) {
        CreateRefundRequest effective = new CreateRefundRequest(
                request.amount(), request.reason(),
                idempotencyKey == null || idempotencyKey.isBlank() ? request.idempotencyKey() : idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentService.createRefund(actor(jwt), paymentId, effective));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Refund page returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PageResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a payment administration authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List refunds",
            description = """
                    PURPOSE:
                    Returns a page of refunds for administration.

                    WHAT THIS API DOES:
                    Filters refunds by status and payment ID.

                    WHEN TO USE:
                    Use when reviewing refunds.

                    AUTHORIZATION:
                    Requires a valid bearer token with a payment administration authority.
                    """)
    @GetMapping("/refunds")
    public ResponseEntity<PageResponse<RefundResponse>> listRefunds(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) UUID paymentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(paymentService.listAdminRefunds(status, paymentId, page, size));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Refund status updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = RefundResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a payment administration authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "REFUND_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Update refund status",
            description = """
                    PURPOSE:
                    Updates a refund's status.

                    WHAT THIS API DOES:
                    Validates the request and updates the refund status.

                    WHEN TO USE:
                    Use when a refund status must be corrected or completed.

                    AUTHORIZATION:
                    Requires a valid bearer token with a payment administration authority.
                    """)
    @PatchMapping("/refunds/{refundId}/status")
    public ResponseEntity<RefundResponse> updateRefundStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID refundId,
            @RequestBody UpdateRefundStatusRequest request) {
        return ResponseEntity.ok(paymentService.updateRefundStatus(actor(jwt), refundId, request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Audit records returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = PaymentAuditResponse.class)))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a payment administration authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List payment audit records",
            description = """
                    PURPOSE:
                    Returns payment audit records.

                    WHAT THIS API DOES:
                    Loads audit records, optionally filtered by payment ID.

                    WHEN TO USE:
                    Use when investigating payment activity.

                    AUTHORIZATION:
                    Requires a valid bearer token with a payment administration authority.
                    """)
    @GetMapping("/audit")
    public ResponseEntity<List<PaymentAuditResponse>> audit(
            @RequestParam(required = false) UUID paymentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(paymentService.listAudit(paymentId, page, size));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Reconciliation summary returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs a payment administration authority.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get reconciliation summary",
            description = """
                    PURPOSE:
                    Returns a payment reconciliation summary.

                    WHAT THIS API DOES:
                    Aggregates payment data for the supplied date range.

                    WHEN TO USE:
                    Use for payment reconciliation.

                    AUTHORIZATION:
                    Requires a valid bearer token with a payment administration authority.
                    """)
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