
package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.InventoryReservation;
import com.revocart.inventoryrefurb.entity.ReservationStatus;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InventoryReservationRepository
        extends JpaRepository<InventoryReservation, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT r
        FROM InventoryReservation r
        WHERE r.id = :id
        """)
    Optional<InventoryReservation> findByIdForUpdate(
            @Param("id") Long id
    );


    List<InventoryReservation> findByOrderId(Long orderId);

    List<InventoryReservation> findByStatus(
            ReservationStatus status
    );

    List<InventoryReservation> findByInventoryBalance_Id(
            Long inventoryBalanceId
    );

    List<InventoryReservation> findByOrderIdAndStatus(
            Long orderId,
            ReservationStatus status
    );

    List<InventoryReservation>
    findByStatusAndExpiresAtBefore(
            ReservationStatus status,
            java.time.Instant expiryTime
    );
}
