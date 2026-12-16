
package com.revocart.catalogsearch.service;

import com.revocart.catalogsearch.dto.request.ProductModelRequest;
import com.revocart.catalogsearch.dto.response.ProductModelResponse;

import java.util.List;
import java.util.UUID;

public interface ProductModelService {

    // Create a new product model
    ProductModelResponse createProductModel(
            ProductModelRequest request
    );

    // Retrieve a product model by ID
    ProductModelResponse getProductModelById(UUID modelId);

    // Retrieve product models by brand
    List<ProductModelResponse> getProductModelsByBrand(
            UUID brandId
    );

    // Retrieve product models by category
    List<ProductModelResponse> getProductModelsByCategory(
            UUID categoryId
    );

    // Retrieve all product models
    List<ProductModelResponse> getAllProductModels();

    // Update an existing product model
    ProductModelResponse updateProductModel(
            UUID modelId,
            ProductModelRequest request
    );

    // Delete a product model
    void deleteProductModel(UUID modelId);
}
