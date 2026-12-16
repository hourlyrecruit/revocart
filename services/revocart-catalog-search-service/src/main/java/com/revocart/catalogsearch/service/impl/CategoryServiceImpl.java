
package com.revocart.catalogsearch.service.impl;

import com.revocart.catalogsearch.dto.request.CategoryRequest;
import com.revocart.catalogsearch.dto.response.CategoryResponse;
import com.revocart.catalogsearch.entity.Category;
import com.revocart.catalogsearch.exception.DuplicateResourceException;
import com.revocart.catalogsearch.exception.ResourceNotFoundException;
import com.revocart.catalogsearch.repository.CategoryRepository;
import com.revocart.catalogsearch.service.CategoryService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class CategoryServiceImpl implements CategoryService {

    private final CategoryRepository categoryRepository;

    public CategoryServiceImpl(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @Override
    public CategoryResponse createCategory(CategoryRequest request) {

        validateDuplicateCategory(request, null);

        Category parentCategory = null;

        if (request.parentCategoryId() != null) {
            parentCategory = findCategoryById(request.parentCategoryId());

            if (!parentCategory.isActive()) {
                throw new IllegalArgumentException(
                        "Parent category must be active"
                );
            }
        }

        Category category = new Category(
                request.name().trim(),
                request.slug().trim(),
                request.description(),
                parentCategory
        );

        return toResponse(categoryRepository.save(category));
    }

    @Override
    @Transactional(readOnly = true)
    public CategoryResponse getCategoryById(UUID categoryId) {

        return toResponse(findCategoryById(categoryId));
    }

    @Override
    @Transactional(readOnly = true)
    public CategoryResponse getCategoryByName(String name) {

        Category category = categoryRepository.findByNameIgnoreCase(name)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Category not found: " + name
                ));

        return toResponse(category);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CategoryResponse> getAllCategories() {

        return categoryRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CategoryResponse> getActiveCategories() {

        return categoryRepository.findByActiveTrue()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    public CategoryResponse updateCategory(
            UUID categoryId,
            CategoryRequest request
    ) {

        Category category = findCategoryById(categoryId);

        validateDuplicateCategory(request, categoryId);

        Category parentCategory = null;

        if (request.parentCategoryId() != null) {

            if (request.parentCategoryId().equals(categoryId)) {
                throw new IllegalArgumentException(
                        "A category cannot be its own parent"
                );
            }

            parentCategory = findCategoryById(request.parentCategoryId());

            if (!parentCategory.isActive()) {
                throw new IllegalArgumentException(
                        "Parent category must be active"
                );
            }
        }

        category.updateDetails(
                request.name().trim(),
                request.slug().trim(),
                request.description(),
                parentCategory
        );

        return toResponse(categoryRepository.save(category));
    }

    @Override
    public CategoryResponse activateCategory(UUID categoryId) {

        Category category = findCategoryById(categoryId);

        category.activate();

        return toResponse(categoryRepository.save(category));
    }

    @Override
    public CategoryResponse deactivateCategory(UUID categoryId) {

        Category category = findCategoryById(categoryId);

        category.deactivate();

        return toResponse(categoryRepository.save(category));
    }

    @Override
    public void deleteCategory(UUID categoryId) {

        Category category = findCategoryById(categoryId);

        List<Category> childCategories =
                categoryRepository.findByParentCategoryId(categoryId);

        if (!childCategories.isEmpty()) {
            throw new IllegalStateException(
                    "Cannot delete a category that has child categories"
            );
        }

        category.deactivate();

        categoryRepository.save(category);
    }
    private void validateDuplicateCategory(
            CategoryRequest request,
            UUID currentCategoryId
    ) {

        categoryRepository.findByNameIgnoreCase(request.name())
                .filter(existing ->
                        currentCategoryId == null ||
                                !existing.getId().equals(currentCategoryId)
                )
                .ifPresent(existing -> {
                    throw new DuplicateResourceException(
                            "Category name already exists: " + request.name()
                    );
                });

        categoryRepository.findBySlugIgnoreCase(request.slug())
                .filter(existing ->
                        currentCategoryId == null ||
                                !existing.getId().equals(currentCategoryId)
                )
                .ifPresent(existing -> {
                    throw new DuplicateResourceException(
                            "Category slug already exists: " + request.slug()
                    );
                });
    }

    private Category findCategoryById(UUID categoryId) {

        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Category not found with ID: " + categoryId
                ));
    }

    private CategoryResponse toResponse(Category category) {

        UUID parentCategoryId = category.getParentCategory() != null
                ? category.getParentCategory().getId()
                : null;

        return new CategoryResponse(
                category.getId(),
                category.getName(),
                category.getSlug(),
                category.getDescription(),
                parentCategoryId,
                category.isActive(),
                category.getCreatedAt(),
                category.getUpdatedAt()
        );
    }
}
