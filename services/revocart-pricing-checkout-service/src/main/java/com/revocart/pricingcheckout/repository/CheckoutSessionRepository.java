package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.CheckoutSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.UUID;

public interface CheckoutSessionRepository extends JpaRepository<CheckoutSession, UUID> {
    Optional<CheckoutSession> findByBuyerIdAndIdempotencyKey(UUID buyerId, String key);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CheckoutSession c where c.id = :id")
    Optional<CheckoutSession> lockById(@Param("id") UUID id);
    Optional<CheckoutSession> findByOrderId(UUID orderId);
}
