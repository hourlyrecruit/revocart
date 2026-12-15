package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.Cart;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.UUID;

public interface CartRepository extends JpaRepository<Cart, UUID> {
    Optional<Cart> findByBuyerIdAndStatus(UUID buyerId, String status);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cart c where c.id = :id and c.buyerId = :buyer and c.status = 'ACTIVE'")
    Optional<Cart> lockOwnedActive(@Param("id") UUID id, @Param("buyer") UUID buyer);
}
