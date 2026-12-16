package com.revocart.inventoryrefurb.mapper;

import com.revocart.inventoryrefurb.dto.response.WarehouseRef;
import com.revocart.inventoryrefurb.dto.response.WarehouseResponse;
import com.revocart.inventoryrefurb.entity.Warehouse;
import org.springframework.stereotype.Component;

@Component
public class WarehouseMapper {

    public WarehouseResponse toResponse(Warehouse warehouse) {
        if (warehouse == null) {
            return null;
        }
        return new WarehouseResponse(
                warehouse.getId(),
                warehouse.getCode(),
                warehouse.getName(),
                warehouse.getAddress(),
                warehouse.isActive(),
                warehouse.getLocationType(),
                warehouse.getStoreId(),
                warehouse.getCreatedAt(),
                warehouse.getUpdatedAt()
        );
    }

    public WarehouseRef toRef(Warehouse warehouse) {
        if (warehouse == null) {
            return null;
        }
        return new WarehouseRef(warehouse.getId(), warehouse.getCode(), warehouse.getName());
    }
}
