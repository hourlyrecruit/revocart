
package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.entity.ProductMedia;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductMediaRepository
        extends JpaRepository<ProductMedia, UUID> {

    List<ProductMedia> findByProduct_IdOrderByDisplayOrderAsc(
            UUID productId
    );

    Optional<ProductMedia> findByProduct_IdAndPrimaryTrue(
            UUID productId
    );

    boolean existsByProduct_IdAndPrimaryTrue(UUID productId);

    void deleteByProduct_Id(UUID productId);

    List<ProductMedia> findByProduct_IdInOrderByDisplayOrderAsc(
            List<UUID> productIds
    );
}
