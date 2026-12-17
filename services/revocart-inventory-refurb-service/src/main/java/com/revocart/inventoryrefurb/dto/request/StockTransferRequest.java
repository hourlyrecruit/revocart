package com.revocart.inventoryrefurb.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public class StockTransferRequest {

    @NotNull(message = "Source inventory balance ID is required")
    private Long sourceBalanceId;

    @NotNull(message = "Destination inventory balance ID is required")
    private Long destinationBalanceId;

    @NotNull(message = "Transfer quantity is required")
    @Positive(message = "Transfer quantity must be greater than zero")
    private Integer quantity;

    @NotBlank(message = "Transfer reason is required")
    private String reason;

    public Long getSourceBalanceId() {
        return sourceBalanceId;
    }

    public void setSourceBalanceId(Long sourceBalanceId) {
        this.sourceBalanceId = sourceBalanceId;
    }

    public Long getDestinationBalanceId() {
        return destinationBalanceId;
    }

    public void setDestinationBalanceId(Long destinationBalanceId) {
        this.destinationBalanceId = destinationBalanceId;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}