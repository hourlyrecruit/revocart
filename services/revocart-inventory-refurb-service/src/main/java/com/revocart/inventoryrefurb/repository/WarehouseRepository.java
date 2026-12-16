package com.revocart.inventoryrefurb.repository;

import com.revocart.inventoryrefurb.entity.Warehouse;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WarehouseRepository extends JpaRepository<Warehouse, UUID> {

    Optional<Warehouse> findByCode(String code);

    Optional<Warehouse> findByStoreId(UUID storeId);

    boolean existsByCode(String code);

    boolean existsByStoreId(UUID storeId);

    List<Warehouse> findAllByOrderByCodeAsc();

    @Query("select w from Warehouse w where w.active = true and w.locationType = 'WAREHOUSE' order by case when w.code = 'MAIN-WH' then 0 else 1 end, w.code asc")
    List<Warehouse> findActiveWarehousesOrdered();
}
