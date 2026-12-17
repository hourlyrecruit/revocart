
package com.revocart.inventoryrefurb.dto.response;

import com.revocart.inventoryrefurb.entity.StockUnitStatus;

import java.time.Instant;

public record InventoryUnitResponse(

        Long id,

        Long inventoryBalanceId,

        String serialNumber,

        String imei,

        StockUnitStatus status,

        Instant receivedAt,

        Instant createdAt

) {
}
