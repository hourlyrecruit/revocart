package com.revocart.catalogsearch.controller;

import com.revocart.catalogsearch.dto.request.ProductModelRequest;
import com.revocart.catalogsearch.dto.response.ProductModelResponse;
import com.revocart.catalogsearch.service.ProductModelService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog/models")
public class ProductModelController {

    private final ProductModelService productModelService;

    public ProductModelController(ProductModelService productModelService) {
        this.productModelService = productModelService;
    }

    // Create product model
    @PostMapping
    public ResponseEntity<ProductModelResponse> createProductModel(
            @Valid @RequestBody ProductModelRequest request) {

        ProductModelResponse response =
                productModelService.createProductModel(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // Get product model by ID
    @GetMapping("/{modelId}")
    public ResponseEntity<ProductModelResponse> getProductModelById(
            @PathVariable UUID modelId) {

        return ResponseEntity.ok(
                productModelService.getProductModelById(modelId)
        );
    }

    // Get product models by brand
    @GetMapping("/brand/{brandId}")
    public ResponseEntity<List<ProductModelResponse>> getProductModelsByBrand(
            @PathVariable UUID brandId) {

        return ResponseEntity.ok(
                productModelService.getProductModelsByBrand(brandId)
        );
    }

    // Get product models by category
    @GetMapping("/category/{categoryId}")
    public ResponseEntity<List<ProductModelResponse>> getProductModelsByCategory(
            @PathVariable UUID categoryId) {

        return ResponseEntity.ok(
                productModelService.getProductModelsByCategory(categoryId)
        );
    }

    // Get all product models
    @GetMapping
    public ResponseEntity<List<ProductModelResponse>> getAllProductModels() {

        return ResponseEntity.ok(
                productModelService.getAllProductModels()
        );
    }

    // Update product model
    @PutMapping("/{modelId}")
    public ResponseEntity<ProductModelResponse> updateProductModel(
            @PathVariable UUID modelId,
            @Valid @RequestBody ProductModelRequest request) {

        return ResponseEntity.ok(
                productModelService.updateProductModel(modelId, request)
        );
    }

    // Delete product model
    @DeleteMapping("/{modelId}")
    public ResponseEntity<Void> deleteProductModel(
            @PathVariable UUID modelId) {

        productModelService.deleteProductModel(modelId);

        return ResponseEntity.noContent().build();
    }
}
