package com.revocart.orderfulfillment.repository;
import com.revocart.orderfulfillment.entity.OrderReturn;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface OrderReturnRepository extends JpaRepository<OrderReturn, UUID> {
    List<OrderReturn> findByOrderId(UUID orderId);
    Optional<OrderReturn> findByOrderIdAndIdempotencyKey(UUID orderId, String key);
}
