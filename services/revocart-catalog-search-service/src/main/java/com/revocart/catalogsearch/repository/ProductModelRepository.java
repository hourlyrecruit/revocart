
package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.entity.ProductModel;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductModelRepository
        extends JpaRepository<ProductModel, UUID> {

    Optional<ProductModel> findByModelNumberIgnoreCase(String modelNumber);

    boolean existsByModelNumberIgnoreCase(String modelNumber);

    List<ProductModel> findByBrandId(UUID brandId);

    List<ProductModel> findByCategoryId(UUID categoryId);

    List<ProductModel> findByActiveTrue();

    @EntityGraph(attributePaths = {"brand", "category"})
    List<ProductModel> findByIdIn(Iterable<UUID> ids);
}
