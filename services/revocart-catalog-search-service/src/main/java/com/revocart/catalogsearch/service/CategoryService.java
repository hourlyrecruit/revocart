
package com.revocart.catalogsearch.service;

import com.revocart.catalogsearch.dto.request.CategoryRequest;
import com.revocart.catalogsearch.dto.response.CategoryResponse;

import java.util.List;
import java.util.UUID;

public interface CategoryService {

    // Create a new category
    CategoryResponse createCategory(CategoryRequest request);

    // Retrieve category by ID
    CategoryResponse getCategoryById(UUID categoryId);

    // Retrieve category by name
    CategoryResponse getCategoryByName(String name);

    // Retrieve all categories
    List<CategoryResponse> getAllCategories();

    // Retrieve active categories
    List<CategoryResponse> getActiveCategories();

    // Update an existing category
    CategoryResponse updateCategory(
            UUID categoryId,
            CategoryRequest request
    );

    // Activate a category
    CategoryResponse activateCategory(UUID categoryId);

    // Deactivate a category
    CategoryResponse deactivateCategory(UUID categoryId);

    // Delete a category
    void deleteCategory(UUID categoryId);
}
