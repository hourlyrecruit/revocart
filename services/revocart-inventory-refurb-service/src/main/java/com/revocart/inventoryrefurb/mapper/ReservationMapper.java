package com.revocart.inventoryrefurb.mapper;

import com.revocart.inventoryrefurb.dto.response.ReservationItemResponse;
import com.revocart.inventoryrefurb.dto.response.ReservationResponse;
import com.revocart.inventoryrefurb.entity.InventoryReservation;
import com.revocart.inventoryrefurb.entity.InventoryReservationItem;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ReservationMapper {

    public ReservationItemResponse toItemResponse(InventoryReservationItem item) {
        return new ReservationItemResponse(
                item.getId(),
                item.getLineType(),
                item.getCatalogProductId(),
                item.getInventoryDeviceId(),
                item.getStockItemId(),
                item.getWarehouseId(),
                item.getQuantity()
        );
    }

    public ReservationResponse toResponse(InventoryReservation reservation, List<InventoryReservationItem> items) {
        return new ReservationResponse(
                reservation.getId(),
                reservation.getReservationReference(),
                reservation.getReferenceType(),
                reservation.getReferenceId(),
                reservation.getCustomerId(),
                reservation.getStatus(),
                reservation.getExpiresAt(),
                reservation.getCommittedAt(),
                reservation.getReleasedAt(),
                reservation.getReleaseReason(),
                items.stream().map(this::toItemResponse).toList(),
                reservation.getCreatedAt(),
                reservation.getUpdatedAt()
        );
    }
}
