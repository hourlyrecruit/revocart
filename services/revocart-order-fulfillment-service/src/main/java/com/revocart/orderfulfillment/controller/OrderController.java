package com.revocart.orderfulfillment.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.orderfulfillment.service.OrderService;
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

@Tag(name = "05 - Order", description = "Manages Order operations for this service.")
@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "List own")
    @GetMapping
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.PageResponse<com.revocart.orderfulfillment.dto.response.OrderSummary>> listOwn(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(orderService.listOwn(UUID.fromString(jwt.getSubject()), status, query, page, size));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Get own")
    @GetMapping("/{id}")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.OrderResponse> getOwn(@AuthenticationPrincipal Jwt jwt,
                                                             @PathVariable UUID id) {
        return ResponseEntity.ok(orderService.getOwn(UUID.fromString(jwt.getSubject()), id));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Cancel own")
    @PostMapping("/{id}/cancel")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.OrderResponse> cancelOwn(@AuthenticationPrincipal Jwt jwt,
                                                                @PathVariable UUID id) {
        return ResponseEntity.ok(orderService.cancelOwn(UUID.fromString(jwt.getSubject()), id));
    }
}
