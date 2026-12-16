package com.revocart.orderfulfillment.controller;

import com.revocart.orderfulfillment.service.OrderService;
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

@RestController
@RequestMapping("/api/v1/admin/orders")
@PreAuthorize("hasRole('ADMIN')")
public class AdminOrderController {

    private final OrderService orderService;

    public AdminOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public ResponseEntity<OrderService.PageResponse<OrderService.OrderSummary>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(orderService.listAdmin(status, query, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrderService.OrderResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(orderService.getAdmin(id));
    }

    @PostMapping("/{id}/status")
    public ResponseEntity<OrderService.OrderResponse> updateStatus(@AuthenticationPrincipal Jwt jwt,
                                                                   @PathVariable UUID id,
                                                                   @RequestBody OrderService.UpdateStatusRequest request) {
        return ResponseEntity.ok(orderService.adminUpdateStatus(UUID.fromString(jwt.getSubject()), id, request));
    }
}
