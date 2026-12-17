
package com.revocart.inventoryrefurb.controller;

import com.revocart.inventoryrefurb.dto.request.InventorySearchRequest;
import com.revocart.inventoryrefurb.dto.response.InventorySearchPageResponse;
import com.revocart.inventoryrefurb.service.InventorySearchService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/inventory/search")
@Tag(
        name = "Inventory Search",
        description = "Inventory filtering, search, pagination and sorting APIs"
)
public class InventorySearchController {

    private final InventorySearchService searchService;

    public InventorySearchController(
            InventorySearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping
    @Operation(
            summary = "Search and filter inventory",
            description = "Search inventory using product ID, SKU, location "
                    + "and product condition with pagination and sorting"
    )
    public ResponseEntity<InventorySearchPageResponse> searchInventory(

            @Parameter(description = "Product ID")
            @RequestParam(required = false)
            Long productId,

            @Parameter(description = "Full or partial SKU")
            @RequestParam(required = false)
            String sku,

            @Parameter(description = "Location ID")
            @RequestParam(required = false)
            Long locationId,

            @Parameter(description = "NEW or REFURBISHED")
            @RequestParam(required = false)
            com.revocart.inventoryrefurb.entity.ProductCondition productCondition,

            @RequestParam(defaultValue = "0")
            int page,

            @RequestParam(defaultValue = "20")
            int size,

            @RequestParam(defaultValue = "updatedAt")
            String sortBy,

            @RequestParam(defaultValue = "DESC")
            String sortDirection) {

        InventorySearchRequest request = new InventorySearchRequest();

        request.setProductId(productId);
        request.setSku(sku);
        request.setLocationId(locationId);
        request.setProductCondition(productCondition);
        request.setPage(page);
        request.setSize(size);
        request.setSortBy(sortBy);
        request.setSortDirection(sortDirection);

        return ResponseEntity.ok(
                searchService.searchInventory(request)
        );
    }
}
