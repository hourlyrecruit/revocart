package com.revocart.inventoryrefurb.dto.response;

import java.time.Instant;

public class StockTransferResponse {

    private String transferReference;
    private Long sourceBalanceId;
    private Long destinationBalanceId;
    private Long sourceLocationId;
    private Long destinationLocationId;
    private Integer quantity;
    private String status;
    private Instant transferredAt;

    public String getTransferReference() {
        return transferReference;
    }

    public void setTransferReference(String transferReference) {
        this.transferReference = transferReference;
    }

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

    public Long getSourceLocationId() {
        return sourceLocationId;
    }

    public void setSourceLocationId(Long sourceLocationId) {
        this.sourceLocationId = sourceLocationId;
    }

    public Long getDestinationLocationId() {
        return destinationLocationId;
    }

    public void setDestinationLocationId(Long destinationLocationId) {
        this.destinationLocationId = destinationLocationId;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getTransferredAt() {
        return transferredAt;
    }

    public void setTransferredAt(Instant transferredAt) {
        this.transferredAt = transferredAt;
    }
}