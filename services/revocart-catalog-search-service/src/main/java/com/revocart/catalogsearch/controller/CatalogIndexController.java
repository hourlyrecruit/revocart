
package com.revocart.catalogsearch.controller;

import com.revocart.catalogsearch.dto.response.CatalogIndexConsistencyResponse;
import com.revocart.catalogsearch.service.CatalogIndexService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog/index")
@Tag(
        name = "Catalog Index Management",
        description = "APIs for managing the Elasticsearch product index"
)
public class CatalogIndexController {

    private final CatalogIndexService catalogIndexService;

    public CatalogIndexController(
            CatalogIndexService catalogIndexService
    ) {
        this.catalogIndexService = catalogIndexService;
    }

    // REBUILD THE COMPLETE PRODUCT SEARCH INDEX
    @PostMapping("/reindex")
    @Operation(
            summary = "Reindex all published products",
            description = "Rebuilds the Elasticsearch product index using published products from the catalog database"
    )
    public ResponseEntity<Map<String, String>> reindexAllProducts() {

        catalogIndexService.reindexAllProducts();

        return ResponseEntity.ok(
                Map.of(
                        "message",
                        "Product reindexing completed successfully"
                )
        );
    }

    // CHECK WHETHER A PRODUCT IS INDEXED
    @GetMapping("/products/{productId}/status")
    @Operation(
            summary = "Check product indexing status",
            description = "Checks whether a product exists in the Elasticsearch index"
    )
    public ResponseEntity<Map<String, Object>> checkProductIndexStatus(
            @PathVariable UUID productId
    ) {

        boolean indexed =
                catalogIndexService.isProductIndexed(productId);

        return ResponseEntity.ok(
                Map.of(
                        "productId", productId,
                        "indexed", indexed
                )
        );
    }

    @GetMapping("/consistency")
    @Operation(
            summary = "Check Elasticsearch index consistency",
            description = "Compares published PostgreSQL products with Elasticsearch documents"
    )
    public ResponseEntity<CatalogIndexConsistencyResponse>
    checkIndexConsistency() {

        return ResponseEntity.ok(
                catalogIndexService.checkIndexConsistency()
        );
    }

    @PostMapping("/repair")
    @Operation(
            summary = "Repair Elasticsearch product index",
            description = "Rebuilds the Elasticsearch index and returns the final consistency report"
    )
    public ResponseEntity<CatalogIndexConsistencyResponse> repairIndex() {

        // Repair the inconsistent documents.
        catalogIndexService.repairIndex();

        // Verify the repaired index.
        CatalogIndexConsistencyResponse report =
                catalogIndexService.checkIndexConsistency();

        return ResponseEntity.ok(report);
    }



}
