package com.revocart.orderfulfillment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.orderfulfillment.dto.request.CreateOrderRequest;
import com.revocart.orderfulfillment.dto.request.PaymentConfirmationRequest;
import com.revocart.orderfulfillment.dto.response.OrderResponse;
import com.revocart.orderfulfillment.exception.ApiException;
import com.revocart.orderfulfillment.exception.ErrorResponse;
import com.revocart.orderfulfillment.service.OrderService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.UUID;

@Tag(name = "04 - Internal Order", description = "Manages internal order creation, payment confirmation, and cancellation.")
@RestController
@RequestMapping("/internal/v1/orders")
public class InternalOrderController {

    private final OrderService orderService;
    private final String internalToken;

    public InternalOrderController(OrderService orderService,
                                   @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.orderService = orderService;
        this.internalToken = internalToken;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Order created.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = OrderResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED, TAX_SPLIT_MISMATCH, DISCOUNT_EXCEEDS_SUBTOTAL or TOTAL_MISMATCH.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "IDEMPOTENCY_KEY_REUSED, ORDER_IN_PROGRESS or RESERVATION_CONFLICT.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "INVENTORY_SERVICE_UNAVAILABLE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Create order",
            description = """
                    PURPOSE:
                    Creates an order for internal callers.

                    WHAT THIS API DOES:
                    Validates the order request, reserves stock, and creates the order.

                    WHEN TO USE:
                    Use during checkout order creation.

                    IMPORTANT BUSINESS RULES:
                    - An Idempotency-Key header may be used to prevent duplicate orders.
                    - Totals, tax split, and discounts are validated.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @PostMapping
    public ResponseEntity<OrderResponse> create(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody CreateOrderRequest request) {
        verify(token);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(orderService.createInternal(request, idempotencyKey));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Order returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = OrderResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get order",
            description = """
                    PURPOSE:
                    Returns one order by ID for internal callers.

                    WHAT THIS API DOES:
                    Loads the order details and items.

                    WHEN TO USE:
                    Use from internal services that need order data.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/{id}")
    public ResponseEntity<OrderResponse> get(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID id) {
        verify(token);
        return ResponseEntity.ok(orderService.getInternal(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment confirmed.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = OrderResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVALID_ORDER_TRANSITION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Mark payment confirmed",
            description = """
                    PURPOSE:
                    Marks an order as paid.

                    WHAT THIS API DOES:
                    Updates the order payment state and moves the order to the next allowed status.

                    WHEN TO USE:
                    Use when the payment service confirms payment.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @PostMapping("/{id}/payment-confirmed")
    public ResponseEntity<OrderResponse> paymentConfirmed(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID id,
            @RequestBody(required = false) PaymentConfirmationRequest request) {
        verify(token);
        return ResponseEntity.ok(orderService.markPaymentConfirmedInternal(id, request == null
                ? new PaymentConfirmationRequest(null, null, null) : request));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Order cancelled.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = OrderResponse.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVALID_ORDER_TRANSITION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Cancel order",
            description = """
                    PURPOSE:
                    Cancels an order for internal callers.

                    WHAT THIS API DOES:
                    Validates the cancellation and updates the order.

                    WHEN TO USE:
                    Use when an internal service cancels an order.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @PostMapping("/{id}/cancel")
    public ResponseEntity<OrderResponse> cancel(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, String> body) {
        verify(token);
        String reason = body == null ? null : body.get("reason");
        UUID actorId = null;
        if (body != null && body.get("actorId") != null) {
            try { actorId = UUID.fromString(body.get("actorId")); } catch (RuntimeException ignored) { }
        }
        return ResponseEntity.ok(orderService.cancelInternal(id, actorId, reason));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Order statistics returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = Map.class))),
            @ApiResponse(responseCode = "403", description = "INTERNAL_TOKEN_INVALID.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get order stats",
            description = """
                    PURPOSE:
                    Returns aggregate order statistics for internal callers.

                    WHAT THIS API DOES:
                    Counts orders for reporting.

                    WHEN TO USE:
                    Use from internal services that need order metrics.

                    AUTHORIZATION:
                    Requires a valid X-Internal-Token header.
                    """)
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> stats(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verify(token);
        return ResponseEntity.ok(orderService.stats());
    }

    private void verify(String providedToken) {
        if (providedToken == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8),
                providedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID", "Internal service token is invalid.");
        }
    }
}