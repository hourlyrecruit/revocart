package com.revocart.catalogsearch.repository;

import com.revocart.catalogsearch.entity.RecommendationRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RecommendationRuleJpaRepository extends JpaRepository<RecommendationRule, UUID> {
}