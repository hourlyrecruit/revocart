
package com.revocart.catalogsearch.service;

import com.revocart.catalogsearch.dto.request.ProductAttributeRequest;
import com.revocart.catalogsearch.dto.response.ProductAttributeResponse;

import java.util.List;
import java.util.UUID;

public interface ProductAttributeService {

    // Create a product attribute
    ProductAttributeResponse createAttribute(
            ProductAttributeRequest request
    );


    // Retrieve an attribute by ID
    ProductAttributeResponse getAttributeById(
            UUID attributeId
    );

    // Retrieve all attributes
    List<ProductAttributeResponse> getAllAttributes();

    // Retrieve attributes associated with a product model
    List<ProductAttributeResponse> getAttributesByModelId(UUID modelId);

    // Update an existing attribute
    ProductAttributeResponse updateAttribute(
            UUID attributeId,
            ProductAttributeRequest request
    );

    // Delete an attribute
    void deleteAttribute(UUID attributeId);
}
