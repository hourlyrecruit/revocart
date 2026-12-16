package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.InventoryRefurbishmentTask;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InventoryRefurbishmentTaskRepository extends JpaRepository<InventoryRefurbishmentTask, UUID> {

    List<InventoryRefurbishmentTask> findByDeviceIdOrderByStartedAtAscIdAsc(UUID deviceId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from InventoryRefurbishmentTask t where t.deviceId = :deviceId and t.status = 'IN_PROGRESS' order by t.startedAt desc")
    List<InventoryRefurbishmentTask> findInProgressForDevice(@Param("deviceId") UUID deviceId);
}
