package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.CouponRedemption;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface CouponRedemptionRepository extends JpaRepository<CouponRedemption, UUID> {
    long countByPromotionIdAndBuyerIdAndStatusIn(UUID promotionId, UUID buyerId, java.util.Collection<String> statuses);
    java.util.Optional<CouponRedemption> findByCheckoutId(UUID checkoutId);
}
