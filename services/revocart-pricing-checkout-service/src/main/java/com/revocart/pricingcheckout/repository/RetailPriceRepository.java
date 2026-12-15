package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.RetailPrice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RetailPriceRepository extends JpaRepository<RetailPrice, UUID> {
    @Query("select p from RetailPrice p where p.productId = :product and p.effectiveFrom <= :now and (p.effectiveTo is null or p.effectiveTo > :now) order by p.effectiveFrom desc")
    List<RetailPrice> findActive(@Param("product") UUID product, @Param("now") Instant now);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from RetailPrice p where p.productId = :product and p.effectiveTo is null")
    List<RetailPrice> lockCurrent(@Param("product") UUID product);
}
