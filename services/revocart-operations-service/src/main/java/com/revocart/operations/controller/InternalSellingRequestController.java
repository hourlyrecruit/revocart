package com.revocart.operations.controller;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.revocart.operations.dto.response.AdminDetail;

import com.revocart.operations.exception.ApiException;
import com.revocart.operations.service.SellingRequestService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.UUID;

@Tag(name = "08 - Internal Selling Request", description = "Manages Internal Selling Request operations for this service.")
@RestController
@RequestMapping("/internal/v1/selling-requests")
public class InternalSellingRequestController {

    private final SellingRequestService sellingRequestService;
    private final String internalToken;

    public InternalSellingRequestController(SellingRequestService sellingRequestService,
                                            @Value("${revocart.internal.token:revocart-local-internal-token}") String internalToken) {
        this.sellingRequestService = sellingRequestService;
        this.internalToken = internalToken;
    }

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> stats(
            @RequestHeader(value = "X-Internal-Token", required = false) String token) {
        verify(token);
        return ResponseEntity.ok(sellingRequestService.stats());
    }

    @Operation(summary = "Get")
    @GetMapping("/{id}")
    public ResponseEntity<AdminDetail> get(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable UUID id) {
        verify(token);
        return ResponseEntity.ok(sellingRequestService.getInternal(id));
    }

    private void verify(String providedToken) {
        if (providedToken == null || !MessageDigest.isEqual(
                internalToken.getBytes(StandardCharsets.UTF_8),
                providedToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "INTERNAL_TOKEN_INVALID", "Internal service token is invalid.");
        }
    }
}
