package com.revocart.orderfulfillment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.orderfulfillment.dto.request.UpdateStatusRequest;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "01 - Admin Order", description = "Manages order administration and status transitions.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/admin/orders")
@PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
public class AdminOrderController {

    private final OrderService orderService;

    public AdminOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Order page returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = PageResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "List orders",
            description = """
                    PURPOSE:
                    Returns a page of orders for administration.

                    WHAT THIS API DOES:
                    Filters orders by status and query text.

                    WHEN TO USE:
                    Use when reviewing orders in administration.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
    @GetMapping
    public ResponseEntity<PageResponse<OrderSummary>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(orderService.listAdmin(status, query, page, size));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Order returned.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = OrderResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Get order",
            description = """
                    PURPOSE:
                    Returns one order by ID for administration.

                    WHAT THIS API DOES:
                    Loads the order details and items.

                    WHEN TO USE:
                    Use when opening an order record.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
    @GetMapping("/{id}")
    public ResponseEntity<OrderResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(orderService.getAdmin(id));
    }

    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Order status updated.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = OrderResponse.class))),
            @ApiResponse(responseCode = "400", description = "VALIDATION_FAILED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "FORBIDDEN; needs ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "ORDER_NOT_FOUND.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "INVALID_ORDER_TRANSITION.", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Operation(summary = "Update order status",
            description = """
                    PURPOSE:
                    Updates an order's status.

                    WHAT THIS API DOES:
                    Validates the requested transition and updates the order.

                    WHEN TO USE:
                    Use when an administrator changes order status.

                    IMPORTANT BUSINESS RULES:
                    - Only allowed status transitions are accepted.

                    AUTHORIZATION:
                    Requires a valid bearer token with ORDER_READ, ORDER_CANCEL or RETURN_APPROVE.
                    """)
    @PostMapping("/{id}/status")
    public ResponseEntity<OrderResponse> updateStatus(@AuthenticationPrincipal Jwt jwt,
                                                      @PathVariable UUID id,
                                                      @RequestBody UpdateStatusRequest request) {
        return ResponseEntity.ok(orderService.adminUpdateStatus(UUID.fromString(jwt.getSubject()), id, request));
    }
}