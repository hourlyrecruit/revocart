package com.revocart.payment.repository;
import com.revocart.payment.entity.PartnerPayout; import java.util.*; import org.springframework.data.jpa.repository.JpaRepository;
public interface PartnerPayoutRepository extends JpaRepository<PartnerPayout,UUID> { Optional<PartnerPayout> findByIdempotencyKey(String key); }
