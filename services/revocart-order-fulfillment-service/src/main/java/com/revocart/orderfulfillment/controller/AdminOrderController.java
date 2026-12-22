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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "01 - Admin Order", description = "Manages Admin Order operations for this service.")
@RestController
@RequestMapping("/api/v1/admin/orders")
@PreAuthorize("hasAnyAuthority('ORDER_READ', 'ORDER_CANCEL', 'RETURN_APPROVE')")
public class AdminOrderController {

    private final OrderService orderService;

    public AdminOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @Operation(summary = "List")
    @GetMapping
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.PageResponse<com.revocart.orderfulfillment.dto.response.OrderSummary>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(orderService.listAdmin(status, query, page, size));
    }

    @Operation(summary = "Get")
    @GetMapping("/{id}")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.OrderResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(orderService.getAdmin(id));
    }

    @Operation(summary = "Update status")
    @PostMapping("/{id}/status")
    public ResponseEntity<com.revocart.orderfulfillment.dto.response.OrderResponse> updateStatus(@AuthenticationPrincipal Jwt jwt,
                                                                   @PathVariable UUID id,
                                                                   @RequestBody com.revocart.orderfulfillment.dto.request.UpdateStatusRequest request) {
        return ResponseEntity.ok(orderService.adminUpdateStatus(UUID.fromString(jwt.getSubject()), id, request));
    }
}
