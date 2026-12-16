
package com.revocart.catalogsearch.controller;

import com.revocart.catalogsearch.dto.request.BrandRequest;
import com.revocart.catalogsearch.dto.response.BrandResponse;
import com.revocart.catalogsearch.service.BrandService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog/brands")
public class BrandController {

    private final BrandService brandService;

    public BrandController(BrandService brandService) {
        this.brandService = brandService;
    }

    // Create brand
    @PostMapping
    public ResponseEntity<BrandResponse> createBrand(
            @Valid @RequestBody BrandRequest request) {

        BrandResponse response = brandService.createBrand(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // Get brand by ID
    @GetMapping("/{brandId}")
    public ResponseEntity<BrandResponse> getBrandById(
            @PathVariable UUID brandId) {

        return ResponseEntity.ok(
                brandService.getBrandById(brandId)
        );
    }

    // Get brand by name
    @GetMapping("/name/{name}")
    public ResponseEntity<BrandResponse> getBrandByName(
            @PathVariable String name) {

        return ResponseEntity.ok(
                brandService.getBrandByName(name)
        );
    }

    // Get all brands
    @GetMapping
    public ResponseEntity<List<BrandResponse>> getAllBrands() {

        return ResponseEntity.ok(
                brandService.getAllBrands()
        );
    }

    // Update brand
    @PutMapping("/{brandId}")
    public ResponseEntity<BrandResponse> updateBrand(
            @PathVariable UUID brandId,
            @Valid @RequestBody BrandRequest request) {

        return ResponseEntity.ok(
                brandService.updateBrand(brandId, request)
        );
    }

    // Delete brand
    @DeleteMapping("/{brandId}")
    public ResponseEntity<Void> deleteBrand(
            @PathVariable UUID brandId) {

        brandService.deleteBrand(brandId);

        return ResponseEntity.noContent().build();
    }
}
