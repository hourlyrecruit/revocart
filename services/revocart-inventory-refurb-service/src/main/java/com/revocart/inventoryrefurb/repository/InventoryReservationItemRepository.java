package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.InventoryReservationItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface InventoryReservationItemRepository extends JpaRepository<InventoryReservationItem, UUID> {

    List<InventoryReservationItem> findByReservationIdOrderByCreatedAtAscIdAsc(UUID reservationId);
}
