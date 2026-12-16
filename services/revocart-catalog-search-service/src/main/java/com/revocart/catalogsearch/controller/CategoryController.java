package com.revocart.catalogsearch.controller;

import com.revocart.catalogsearch.dto.request.CategoryRequest;
import com.revocart.catalogsearch.dto.response.CategoryResponse;
import com.revocart.catalogsearch.service.CategoryService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catalog/categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    // Create category
    @PostMapping
    public ResponseEntity<CategoryResponse> createCategory(
            @Valid @RequestBody CategoryRequest request) {

        CategoryResponse response =
                categoryService.createCategory(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // Get category by ID
    @GetMapping("/{categoryId}")
    public ResponseEntity<CategoryResponse> getCategoryById(
            @PathVariable UUID categoryId) {

        return ResponseEntity.ok(
                categoryService.getCategoryById(categoryId)
        );
    }

    // Get category by name
    @GetMapping("/name/{name}")
    public ResponseEntity<CategoryResponse> getCategoryByName(
            @PathVariable String name) {

        return ResponseEntity.ok(
                categoryService.getCategoryByName(name)
        );
    }

    // Get all categories
    @GetMapping
    public ResponseEntity<List<CategoryResponse>> getAllCategories() {

        return ResponseEntity.ok(
                categoryService.getAllCategories()
        );
    }

    // Get active categories
    @GetMapping("/active")
    public ResponseEntity<List<CategoryResponse>> getActiveCategories() {

        return ResponseEntity.ok(
                categoryService.getActiveCategories()
        );
    }

    // Update category
    @PutMapping("/{categoryId}")
    public ResponseEntity<CategoryResponse> updateCategory(
            @PathVariable UUID categoryId,
            @Valid @RequestBody CategoryRequest request) {

        return ResponseEntity.ok(
                categoryService.updateCategory(categoryId, request)
        );
    }

    // Activate category
    @PatchMapping("/{categoryId}/activate")
    public ResponseEntity<CategoryResponse> activateCategory(
            @PathVariable UUID categoryId) {

        return ResponseEntity.ok(
                categoryService.activateCategory(categoryId)
        );
    }

    // Deactivate category
    @PatchMapping("/{categoryId}/deactivate")
    public ResponseEntity<CategoryResponse> deactivateCategory(
            @PathVariable UUID categoryId) {

        return ResponseEntity.ok(
                categoryService.deactivateCategory(categoryId)
        );
    }

    // Delete category
    @DeleteMapping("/{categoryId}")
    public ResponseEntity<Void> deleteCategory(
            @PathVariable UUID categoryId) {

        categoryService.deleteCategory(categoryId);

        return ResponseEntity.noContent().build();
    }
}
