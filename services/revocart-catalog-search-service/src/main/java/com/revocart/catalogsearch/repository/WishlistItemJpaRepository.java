package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.entity.WishlistItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface WishlistItemJpaRepository extends JpaRepository<WishlistItem, UUID> {
}