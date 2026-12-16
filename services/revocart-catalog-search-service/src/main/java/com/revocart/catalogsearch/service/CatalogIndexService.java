
package com.revocart.catalogsearch.service;

import com.revocart.catalogsearch.dto.response.CatalogIndexConsistencyResponse;

import java.util.UUID;

public interface CatalogIndexService {

    // Index a published product
    void indexProduct(UUID productId);

    // Update an existing product in the search index
    void updateProductIndex(UUID productId);

    // Remove a product from the search index
    void removeProductFromIndex(UUID productId);

    // Rebuild the complete product search index
    void reindexAllProducts();

    // Check whether a product exists in the search index
    boolean isProductIndexed(UUID productId);
    // Check consistency between PostgreSQL and Elasticsearch
    CatalogIndexConsistencyResponse checkIndexConsistency();
    void repairIndex();
}
