package com.revocart.pricingcheckout.repository;

import com.revocart.pricingcheckout.entity.CheckoutLineSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface CheckoutLineSnapshotRepository extends JpaRepository<CheckoutLineSnapshot, UUID> {
    List<CheckoutLineSnapshot> findByCheckoutId(UUID checkoutId);
}
