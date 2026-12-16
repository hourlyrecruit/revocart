
package com.revocart.catalogsearch.controller;

import com.revocart.catalogsearch.dto.request.ProductAttributeRequest;
import com.revocart.catalogsearch.dto.response.ProductAttributeResponse;
import com.revocart.catalogsearch.service.ProductAttributeService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog/attributes")
public class ProductAttributeController {

    private final ProductAttributeService productAttributeService;

    public ProductAttributeController(
            ProductAttributeService productAttributeService) {
        this.productAttributeService = productAttributeService;
    }

    // Create product attribute
    @PostMapping
    public ResponseEntity<ProductAttributeResponse> createAttribute(
            @Valid @RequestBody ProductAttributeRequest request) {

        ProductAttributeResponse response =
                productAttributeService.createAttribute(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // Get attribute by ID
    @GetMapping("/{attributeId}")
    public ResponseEntity<ProductAttributeResponse> getAttributeById(
            @PathVariable UUID attributeId) {

        return ResponseEntity.ok(
                productAttributeService.getAttributeById(attributeId)
        );
    }

    // Get all attributes
    @GetMapping
    public ResponseEntity<List<ProductAttributeResponse>> getAllAttributes() {

        return ResponseEntity.ok(
                productAttributeService.getAllAttributes()
        );
    }

    // Get attributes by product model ID
    @GetMapping("/model/{modelId}")
    public ResponseEntity<List<ProductAttributeResponse>> getAttributesByModelId(
            @PathVariable UUID modelId) {

        return ResponseEntity.ok(
                productAttributeService.getAttributesByModelId(modelId)
        );
    }

    // Update attribute
    @PutMapping("/{attributeId}")
    public ResponseEntity<ProductAttributeResponse> updateAttribute(
            @PathVariable UUID attributeId,
            @Valid @RequestBody ProductAttributeRequest request) {

        return ResponseEntity.ok(
                productAttributeService.updateAttribute(attributeId, request)
        );
    }

    // Delete attribute
    @DeleteMapping("/{attributeId}")
    public ResponseEntity<Void> deleteAttribute(
            @PathVariable UUID attributeId) {

        productAttributeService.deleteAttribute(attributeId);

        return ResponseEntity.noContent().build();
    }
}
