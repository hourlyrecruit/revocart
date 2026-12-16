
package com.revocart.catalogsearch.controller;

import com.revocart.catalogsearch.dto.request.ProductMediaReorderRequest;
import com.revocart.catalogsearch.dto.request.ProductMediaRequest;
import com.revocart.catalogsearch.dto.response.ProductMediaResponse;
import com.revocart.catalogsearch.service.ProductMediaService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog")
public class ProductMediaController {

    private final ProductMediaService productMediaService;

    public ProductMediaController(ProductMediaService productMediaService) {
        this.productMediaService = productMediaService;
    }

    // Add media to a product
    @PostMapping("/products/{productId}/media")
    public ResponseEntity<ProductMediaResponse> addProductMedia(
            @PathVariable UUID productId,
            @Valid @RequestBody ProductMediaRequest request) {

        ProductMediaResponse response =
                productMediaService.addProductMedia(productId, request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // Get media by ID
    @GetMapping("/media/{mediaId}")
    public ResponseEntity<ProductMediaResponse> getMediaById(
            @PathVariable UUID mediaId) {

        return ResponseEntity.ok(
                productMediaService.getMediaById(mediaId)
        );
    }

    // Get all media associated with a product
    @GetMapping("/products/{productId}/media")
    public ResponseEntity<List<ProductMediaResponse>> getMediaByProductId(
            @PathVariable UUID productId) {

        return ResponseEntity.ok(
                productMediaService.getMediaByProductId(productId)
        );
    }

    // Update media metadata
    @PutMapping("/media/{mediaId}")
    public ResponseEntity<ProductMediaResponse> updateProductMedia(
            @PathVariable UUID mediaId,
            @Valid @RequestBody ProductMediaRequest request) {

        return ResponseEntity.ok(
                productMediaService.updateProductMedia(mediaId, request)
        );
    }

    // Set primary media
    @PatchMapping("/media/{mediaId}/primary")
    public ResponseEntity<ProductMediaResponse> setPrimaryMedia(
            @PathVariable UUID mediaId) {

        return ResponseEntity.ok(
                productMediaService.setPrimaryMedia(mediaId)
        );
    }

    // Delete media
    @DeleteMapping("/media/{mediaId}")
    public ResponseEntity<Void> deleteProductMedia(
            @PathVariable UUID mediaId) {

        productMediaService.deleteProductMedia(mediaId);

        return ResponseEntity.noContent().build();
    }

    // Reorder product media
    @PutMapping("/products/{productId}/media/reorder")
    public ResponseEntity<List<ProductMediaResponse>> reorderProductMedia(
            @PathVariable UUID productId,
            @Valid @RequestBody ProductMediaReorderRequest request
    ) {
        return ResponseEntity.ok(
                productMediaService.reorderProductMedia(
                        productId,
                        request.mediaIds()
                )
        );
    }
}
