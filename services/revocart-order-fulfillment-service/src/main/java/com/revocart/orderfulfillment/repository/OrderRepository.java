package com.revocart.orderfulfillment.repository;
import com.revocart.orderfulfillment.domain.OrderStatus;
import com.revocart.orderfulfillment.entity.Order;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;
public interface OrderRepository extends JpaRepository<Order, UUID> {
    Optional<Order> findByCheckoutId(UUID checkoutId);
    Page<Order> findByBuyerId(UUID buyerId, Pageable pageable);
    Page<Order> findByStatus(OrderStatus status, Pageable pageable);
    Page<Order> findByBuyerIdAndStatus(UUID buyerId, OrderStatus status, Pageable pageable);
}
