package com.revocart.orderfulfillment.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.orderfulfillment.exception.ApiException;
import com.revocart.orderfulfillment.service.OrderService;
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

@Tag(name = "04 - Internal Order", description = "Manages Internal Order operations for this service.")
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

    @Operation(summary = "Create")
    @PostMapping
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.OrderResponse> create(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody com.revocart.orderfulfillment.dto.request.CreateOrderRequest request) {
        verify(token);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(orderService.createInternal(request, idempotencyKey));
    }

    @Operation(summary = "Get")
    @GetMapping("/{id}")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.OrderResponse> get(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID id) {
        verify(token);
        return ResponseEntity.ok(orderService.getInternal(id));
    }

    @Operation(summary = "Payment confirmed")
    @PostMapping("/{id}/payment-confirmed")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.OrderResponse> paymentConfirmed(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID id,
            @RequestBody(required = false) com.revocart.orderfulfillment.dto.request.PaymentConfirmationRequest request) {
        verify(token);
        return ResponseEntity.ok(orderService.markPaymentConfirmedInternal(id, request == null
                ? new com.revocart.orderfulfillment.dto.request.PaymentConfirmationRequest(null, null, null) : request));
    }

    @Operation(summary = "Cancel")
    @PostMapping("/{id}/cancel")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.OrderResponse> cancel(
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
