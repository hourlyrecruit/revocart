package com.revocart.supportnotification.repository;

import com.revocart.supportnotification.entity.NotificationDelivery;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface NotificationDeliveryJpaRepository extends JpaRepository<NotificationDelivery, UUID> {
    long countByStatus(String status);
    List<NotificationDelivery> findByUserId(UUID userId);
    List<NotificationDelivery> findByStatus(String status);
}
