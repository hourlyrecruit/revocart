
package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.UsedDeviceIntake;
import com.revocart.inventoryrefurb.entity.UsedDeviceIntakeStatus;
import com.revocart.inventoryrefurb.entity.UsedDeviceSourceType;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UsedDeviceIntakeRepository
        extends JpaRepository<UsedDeviceIntake, Long> {

    Optional<UsedDeviceIntake> findBySerialNumber(String serialNumber);

    Optional<UsedDeviceIntake> findByImei(String imei);

    List<UsedDeviceIntake> findByProductId(Long productId);

    List<UsedDeviceIntake> findByLocationId(Long locationId);

    List<UsedDeviceIntake> findByIntakeStatus(
            UsedDeviceIntakeStatus intakeStatus
    );

    List<UsedDeviceIntake> findBySourceType(
            UsedDeviceSourceType sourceType
    );

    boolean existsBySerialNumber(String serialNumber);

    boolean existsByImei(String imei);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT intake
        FROM UsedDeviceIntake intake
        WHERE intake.id = :id
        """)
    Optional<UsedDeviceIntake> findByIdForUpdate(
            @Param("id") Long id
    );
}
