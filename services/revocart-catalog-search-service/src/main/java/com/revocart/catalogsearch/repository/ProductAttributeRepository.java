
package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.entity.ProductAttribute;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductAttributeRepository
        extends JpaRepository<ProductAttribute, UUID> {

    List<ProductAttribute> findByModelId(UUID modelId);

    Optional<ProductAttribute> findByModelIdAndNameIgnoreCase(
            UUID modelId,
            String name
    );

    boolean existsByModelIdAndNameIgnoreCase(
            UUID modelId,
            String name
    );

    List<ProductAttribute> findByModelIdAndAttributeGroupIgnoreCase(
            UUID modelId,
            String attributeGroup
    );

    List<ProductAttribute> findByModelIdIn(List<UUID> modelIds);
}
