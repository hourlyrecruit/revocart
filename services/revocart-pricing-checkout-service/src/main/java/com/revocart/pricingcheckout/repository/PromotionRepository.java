package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.Promotion;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PromotionRepository extends JpaRepository<Promotion, UUID> {
    Optional<Promotion> findByCodeIgnoreCase(String code);
    Optional<Promotion> findByCreationIdempotencyKey(String key);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Promotion p where upper(p.code) = upper(:code)")
    Optional<Promotion> lockByCode(@Param("code") String code);
    @Query("select p from Promotion p where p.promotionType = 'CAMPAIGN' and p.active = true and p.startsAt <= :now and (p.endsAt is null or p.endsAt > :now) and (p.productId is null or p.productId = :product)")
    List<Promotion> findActiveCampaigns(@Param("now") Instant now, @Param("product") UUID product);
}
