
package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.entity.ProductModeration;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ProductModerationRepository
        extends JpaRepository<ProductModeration, UUID> {

    List<ProductModeration> findByProductIdOrderByModeratedAtDesc(
            UUID productId
    );

    List<ProductModeration> findByModeratorId(UUID moderatorId);

}
