
package com.revocart.catalogsearch.controller;

import com.revocart.catalogsearch.dto.request.ProductModerationRequest;
import com.revocart.catalogsearch.dto.response.ProductDetailResponse;
import com.revocart.catalogsearch.dto.response.ProductModerationResponse;
import com.revocart.catalogsearch.service.ProductModerationService;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog/moderation")
public class ProductModerationController {

    private final ProductModerationService moderationService;

    public ProductModerationController(
            ProductModerationService moderationService
    ) {
        this.moderationService = moderationService;
    }

    // SUBMIT PRODUCT FOR MODERATION

    @PostMapping("/products/{productId}/submit")
    public ResponseEntity<ProductDetailResponse> submitForModeration(
            @PathVariable UUID productId
    ) {

        return ResponseEntity.ok(
                moderationService.submitForModeration(productId)
        );
    }

    // GET PENDING PRODUCTS

    @GetMapping("/pending")
    public ResponseEntity<List<ProductDetailResponse>>
    getPendingModerationProducts() {

        return ResponseEntity.ok(
                moderationService.getPendingModerationProducts()
        );
    }

    // APPROVE PRODUCT

    @PostMapping("/products/{productId}/approve")
    public ResponseEntity<ProductDetailResponse> approveProduct(
            @PathVariable UUID productId,
            @Valid @RequestBody(required = false)
            ProductModerationRequest request
    ) {

        return ResponseEntity.ok(
                moderationService.approveProduct(productId, request)
        );
    }

    // REJECT PRODUCT

    @PostMapping("/products/{productId}/reject")
    public ResponseEntity<ProductDetailResponse> rejectProduct(
            @PathVariable UUID productId,
            @Valid @RequestBody ProductModerationRequest request
    ) {

        return ResponseEntity.ok(
                moderationService.rejectProduct(productId, request)
        );
    }

    // GET CURRENT MODERATION STATUS

    @GetMapping("/products/{productId}/status")
    public ResponseEntity<ProductDetailResponse> getModerationStatus(
            @PathVariable UUID productId
    ) {

        return ResponseEntity.ok(
                moderationService.getModerationStatus(productId)
        );
    }

    // GET MODERATION AUDIT HISTORY

    @GetMapping("/products/{productId}/history")
    public ResponseEntity<List<ProductModerationResponse>>
    getModerationHistory(
            @PathVariable UUID productId
    ) {

        return ResponseEntity.ok(
                moderationService.getModerationHistory(productId)
        );
    }
}
