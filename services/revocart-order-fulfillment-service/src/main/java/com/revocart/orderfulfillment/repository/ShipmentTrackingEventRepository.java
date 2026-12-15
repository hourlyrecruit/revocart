package com.revocart.orderfulfillment.repository;
import com.revocart.orderfulfillment.entity.ShipmentTrackingEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;
public interface ShipmentTrackingEventRepository extends JpaRepository<ShipmentTrackingEvent, UUID> {
    Optional<ShipmentTrackingEvent> findByShipmentIdAndCarrierEventId(UUID shipmentId, String carrierEventId);
}
