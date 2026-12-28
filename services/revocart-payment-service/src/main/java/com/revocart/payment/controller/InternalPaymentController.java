package com.revocart.payment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.payment.dto.request.SellingPaymentRecordRequest;
import com.revocart.payment.dto.response.SellingPaymentResponse;
import com.revocart.payment.exception.ApiException;
import com.revocart.payment.exception.ErrorResponse;
import com.revocart.payment.service.PaymentService;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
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

@Tag(name = "02 - Internal Payment", description = "Manages internal payment statistics and selling payout records.")
@RestController
@RequestMapping("/internal/v1")
public class InternalPaymentController {

    private final PaymentService paymentService;
    private final String internalToken;

    public InternalPaymentController(PaymentService paymentService,
                                     @Value("${revocart.internal.token:}") String internalToken) {
        this.paymentService = paymentService;
        this.internalToken = internalToken;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment statistics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get payment stats",
            description = """
                    PURPOSE:
                    Returns aggregate payment statistics for internal callers.

                    WHAT THIS API DOES:
                    Counts payments for reporting.

                    WHEN TO USE:
                    Use from internal services that need payment metrics.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/payments/stats")
    public ResponseEntity<Map<String, Object>> stats(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verify(token);
        return ResponseEntity.ok(paymentService.stats());
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment status returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get payment status by order",
            description = """
                    PURPOSE:
                    Returns payment status for an order.

                    WHAT THIS API DOES:
                    Looks up the payment state linked to the order.

                    WHEN TO USE:
                    Use from internal services that need order payment state.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/payments/order-status")
    public ResponseEntity<Map<String, Object>> paymentStatusByOrder(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestParam UUID orderId) {
        verify(token);
        return ResponseEntity.ok(paymentService.getPaymentStatusByOrder(orderId));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Selling payment recorded.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = SellingPaymentResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Record selling payment",
            description = """
                    PURPOSE:
                    Records a payout for a customer selling request.

                    WHAT THIS API DOES:
                    Validates and stores the selling payment record.

                    WHEN TO USE:
                    Use when a customer is paid for a sold device.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @PostMapping("/selling-payments")
    public ResponseEntity<SellingPaymentResponse> recordSellingPayment(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestBody SellingPaymentRecordRequest request) {
        verify(token);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentService.recordSellingPaymentInternal(request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Selling payments returned.", content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = SellingPaymentResponse.class)))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List selling payments",
            description = """
                    PURPOSE:
                    Returns selling payments for a selling request.

                    WHAT THIS API DOES:
                    Lists payout records linked to the request ID.

                    WHEN TO USE:
                    Use from internal services that need payout records.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/selling-payments")
    public ResponseEntity<List<SellingPaymentResponse>> listSellingPayments(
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