
package com.revocart.catalogsearch.service;

import com.revocart.catalogsearch.dto.request.BrandRequest;
import com.revocart.catalogsearch.dto.response.BrandResponse;

import java.util.List;
import java.util.UUID;

public interface BrandService {

    // Create a new brand
    BrandResponse createBrand(BrandRequest request);

    // Retrieve a brand by ID
    BrandResponse getBrandById(UUID brandId);

    // Retrieve a brand by name
    BrandResponse getBrandByName(String name);

    // Retrieve all brands
    List<BrandResponse> getAllBrands();

    // Update an existing brand
    BrandResponse updateBrand(UUID brandId, BrandRequest request);

    // Delete a brand
    void deleteBrand(UUID brandId);
}
