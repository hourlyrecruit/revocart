
package com.revocart.catalogsearch.controller;

import com.revocart.catalogsearch.dto.request.CreateProductRequest;
import com.revocart.catalogsearch.dto.request.UpdateProductRequest;
import com.revocart.catalogsearch.dto.response.ProductDetailResponse;

import com.revocart.catalogsearch.entity.ProductType;
import com.revocart.catalogsearch.entity.PublicationStatus;

import com.revocart.catalogsearch.service.CatalogProductService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog/products")
@Tag(
        name = "Catalog Product Management",
        description = "APIs for creating, retrieving and managing catalog products"
)
public class CatalogProductController {

    private final CatalogProductService productService;

    public CatalogProductController(
            CatalogProductService productService
    ) {
        this.productService = productService;
    }

    // CREATE PRODUCT
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a catalog product")
    public ProductDetailResponse createProduct(
            @Valid @RequestBody CreateProductRequest request
    ) {
        return productService.createProduct(request);
    }

    // GET PRODUCT BY ID
    @GetMapping("/{productId}")
    @Operation(summary = "Get product by ID")
    public ProductDetailResponse getProductById(
            @PathVariable UUID productId
    ) {
        return productService.getProductById(productId);
    }

    // GET PRODUCT BY SKU
    @GetMapping("/sku/{sku}")
    @Operation(summary = "Get product by SKU")
    public ProductDetailResponse getProductBySku(
            @PathVariable String sku
    ) {
        return productService.getProductBySku(sku);
    }

    // GET PRODUCTS BY PUBLICATION STATUS
    @GetMapping("/status/{publicationStatus}")
    @Operation(summary = "Get products by publication status")
    public List<ProductDetailResponse> getProductsByPublicationStatus(
            @PathVariable PublicationStatus publicationStatus
    ) {
        return productService.getProductsByPublicationStatus(
                publicationStatus
        );
    }

    // GET PRODUCTS BY TYPE
    @GetMapping("/type/{productType}")
    @Operation(summary = "Get products by type")
    public List<ProductDetailResponse> getProductsByType(
            @PathVariable ProductType productType
    ) {
        return productService.getProductsByType(productType);
    }

    // UPDATE PRODUCT
    @PutMapping("/{productId}")
    @Operation(summary = "Update a draft catalog product")
    public ProductDetailResponse updateProduct(
            @PathVariable UUID productId,
            @Valid @RequestBody UpdateProductRequest request
    ) {
        return productService.updateProduct(productId, request);
    }

    // SUBMIT FOR MODERATION
    @PostMapping("/{productId}/submit-for-moderation")
    @Operation(summary = "Submit product for moderation")
    public ProductDetailResponse submitForModeration(
            @PathVariable UUID productId
    ) {
        return productService.submitForModeration(productId);
    }

    // APPROVE PRODUCT CONTENT
    @PostMapping("/{productId}/approve")
    @Operation(summary = "Approve product content")
    public ProductDetailResponse approveContent(
            @PathVariable UUID productId
    ) {
        return productService.approveContent(productId);
    }

    // REJECT PRODUCT CONTENT
    @PostMapping("/{productId}/reject")
    @Operation(summary = "Reject product content")
    public ProductDetailResponse rejectContent(
            @PathVariable UUID productId
    ) {
        return productService.rejectContent(productId);
    }

    // PUBLISH PRODUCT
    @PostMapping("/{productId}/publish")
    @Operation(summary = "Publish an approved product")
    public ProductDetailResponse publishProduct(
            @PathVariable UUID productId
    ) {
        return productService.publishProduct(productId);
    }

    // UNPUBLISH PRODUCT

    @PostMapping("/{productId}/unpublish")
    public ResponseEntity<ProductDetailResponse> unpublishProduct(
            @PathVariable UUID productId
    ) {
        return ResponseEntity.ok(
                productService.unpublishProduct(productId)
        );
    }


    // ARCHIVE PRODUCT
    @PostMapping("/{productId}/archive")
    @Operation(summary = "Archive a product")
    public ProductDetailResponse archiveProduct(
            @PathVariable UUID productId
    ) {
        return productService.archiveProduct(productId);
    }
}
