package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.InventoryReservation;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InventoryReservationRepository extends JpaRepository<InventoryReservation, UUID> {

    Optional<InventoryReservation> findByReservationReference(String reservationReference);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from InventoryReservation r where r.reservationReference = :reference")
    Optional<InventoryReservation> findByReservationReferenceForUpdate(@Param("reference") String reference);

    @Query("select r.reservationReference from InventoryReservation r where r.status = 'ACTIVE' and r.expiresAt <= :now order by r.expiresAt asc")
    List<String> findOverdueActiveReferences(@Param("now") Instant now, Pageable pageable);

    List<InventoryReservation> findByStatus(String status);
}
