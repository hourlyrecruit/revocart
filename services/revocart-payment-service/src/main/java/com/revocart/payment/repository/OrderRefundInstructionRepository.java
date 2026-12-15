package com.revocart.payment.repository;
import com.revocart.payment.entity.OrderRefundInstruction; import java.util.*; import org.springframework.data.jpa.repository.JpaRepository;
public interface OrderRefundInstructionRepository extends JpaRepository<OrderRefundInstruction,UUID> { List<OrderRefundInstruction> findByOrderIdAndProcessedFalseAndRefundEligibleTrue(UUID orderId); }
