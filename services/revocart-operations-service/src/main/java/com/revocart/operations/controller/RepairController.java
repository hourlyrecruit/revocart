package com.revocart.operations.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.request.RepairBookingRequest;
import com.revocart.operations.dto.request.RepairEstimateRequest;
import com.revocart.operations.dto.response.RepairBookingResponse;
import com.revocart.operations.service.RepairService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "10 - Repair", description = "Manages Repair operations for this service.")
@RestController
@RequestMapping("/api/v1/repairs")
public class RepairController {

    private final RepairService repairService;

    public RepairController(RepairService repairService) {
        this.repairService = repairService;
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Book")
    @PostMapping
    public ResponseEntity<RepairBookingResponse> book(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody RepairBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(repairService.book(UUID.fromString(jwt.getSubject()), request));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Mine")
    @GetMapping("/mine")
    public ResponseEntity<List<RepairBookingResponse>> mine(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(repairService.listMine(UUID.fromString(jwt.getSubject())));
    }

    @PreAuthorize("hasRole('BUYER')")
    @Operation(summary = "Estimate")
    @PostMapping("/{id}/estimate")
    public ResponseEntity<RepairBookingResponse> estimate(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody(required = false) RepairEstimateRequest body) {
        boolean approved = body != null && Boolean.TRUE.equals(body.approved());
        return ResponseEntity.ok(repairService.estimate(UUID.fromString(jwt.getSubject()), id, approved));
    }
}