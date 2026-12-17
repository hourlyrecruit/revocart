package com.revocart.inventoryrefurb.dto.response;

import java.math.BigDecimal;

public class InventoryUnitCostResponse {

    private Long inventoryBalanceId;
    private Long productId;
    private String sku;
    private Long locationId;
    private String productCondition;
    private BigDecimal unitCost;
    private String reason;

    public InventoryUnitCostResponse() {
    }

    public InventoryUnitCostResponse(
            Long inventoryBalanceId,
            Long productId,
            String sku,
            Long locationId,
            String productCondition,
            BigDecimal unitCost,
            String reason) {
        this.inventoryBalanceId = inventoryBalanceId;
        this.productId = productId;
        this.sku = sku;
        this.locationId = locationId;
        this.productCondition = productCondition;
        this.unitCost = unitCost;
        this.reason = reason;
    }

    public Long getInventoryBalanceId() {
        return inventoryBalanceId;
    }

    public Long getProductId() {
        return productId;
    }

    public String getSku() {
        return sku;
    }

    public Long getLocationId() {
        return locationId;
    }

    public String getProductCondition() {
        return productCondition;
    }

    public BigDecimal getUnitCost() {
        return unitCost;
    }

    public String getReason() {
        return reason;
    }
}