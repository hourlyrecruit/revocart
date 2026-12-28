package com.revocart.orderfulfillment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.orderfulfillment.dto.response.OrderResponse;
import com.revocart.orderfulfillment.dto.response.OrderSummary;
import com.revocart.orderfulfillment.dto.response.PageResponse;
import com.revocart.orderfulfillment.exception.ErrorResponse;
import com.revocart.orderfulfillment.service.OrderService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "05 - Order", description = "Manages buyer order operations.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Buyer order page returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PageResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "List own orders",
            description = """
                    PURPOSE:
                    Returns a page of the authenticated buyer's orders.

                    WHAT THIS API DOES:
                    Filters the caller's orders by status and query text.

                    WHEN TO USE:
                    Use when a buyer views order history.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @GetMapping
    public ResponseEntity<PageResponse<OrderSummary>> listOwn(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(orderService.listOwn(UUID.fromString(jwt.getSubject()), status, query, page, size));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Buyer order returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = OrderResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Get own order",
            description = """
                    PURPOSE:
                    Returns one order owned by the authenticated buyer.

                    WHAT THIS API DOES:
                    Loads the order details for the caller.

                    WHEN TO USE:
                    Use when a buyer opens an order.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @GetMapping("/{id}")
    public ResponseEntity<OrderResponse> getOwn(@AuthenticationPrincipal Jwt jwt,
                                                @PathVariable UUID id) {
        return ResponseEntity.ok(orderService.getOwn(UUID.fromString(jwt.getSubject()), id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Order cancelled.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = OrderResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; buyer role required.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVALID_ORDER_TRANSITION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Cancel own order",
            description = """
                    PURPOSE:
                    Cancels an order owned by the authenticated buyer.

                    WHAT THIS API DOES:
                    Validates the cancellation and updates the order.

                    WHEN TO USE:
                    Use when a buyer cancels an order.

                    IMPORTANT BUSINESS RULES:
                    - Only allowed order transitions are accepted.

                    AUTHORIZATION:
                    Requires a valid bearer token with the BUYER role.
                    """)
    @PostMapping("/{id}/cancel")
    public ResponseEntity<OrderResponse> cancelOwn(@AuthenticationPrincipal Jwt jwt,
                                                   @PathVariable UUID id) {
        return ResponseEntity.ok(orderService.cancelOwn(UUID.fromString(jwt.getSubject()), id));
    }
}