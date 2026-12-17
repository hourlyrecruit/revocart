package com.revocart.inventoryrefurb.dto.response;

public class InventoryRefurbDashboardResponse {

    private long totalInventoryBalances;
    private long totalStockQuantity;
    private long availableStockQuantity;
    private long reservedStockQuantity;

    private long totalInventoryUnits;
    private long availableUnits;
    private long reservedUnits;
    private long soldUnits;
    private long damagedUnits;
    private long unitsUnderInspection;
    private long unitsUnderRefurbishment;
    private long quarantinedUnits;

    private long totalRefurbishmentJobs;
    private long pendingRefurbishmentJobs;
    private long inProgressRefurbishmentJobs;
    private long completedRefurbishmentJobs;
    private long failedRefurbishmentJobs;
    private long cancelledRefurbishmentJobs;

    public InventoryRefurbDashboardResponse() {
    }

    public long getTotalInventoryBalances() {
        return totalInventoryBalances;
    }

    public void setTotalInventoryBalances(long totalInventoryBalances) {
        this.totalInventoryBalances = totalInventoryBalances;
    }

    public long getTotalStockQuantity() {
        return totalStockQuantity;
    }

    public void setTotalStockQuantity(long totalStockQuantity) {
        this.totalStockQuantity = totalStockQuantity;
    }

    public long getAvailableStockQuantity() {
        return availableStockQuantity;
    }

    public void setAvailableStockQuantity(long availableStockQuantity) {
        this.availableStockQuantity = availableStockQuantity;
    }

    public long getReservedStockQuantity() {
        return reservedStockQuantity;
    }

    public void setReservedStockQuantity(long reservedStockQuantity) {
        this.reservedStockQuantity = reservedStockQuantity;
    }

    public long getTotalInventoryUnits() {
        return totalInventoryUnits;
    }

    public void setTotalInventoryUnits(long totalInventoryUnits) {
        this.totalInventoryUnits = totalInventoryUnits;
    }

    public long getAvailableUnits() {
        return availableUnits;
    }

    public void setAvailableUnits(long availableUnits) {
        this.availableUnits = availableUnits;
    }

    public long getReservedUnits() {
        return reservedUnits;
    }

    public void setReservedUnits(long reservedUnits) {
        this.reservedUnits = reservedUnits;
    }

    public long getSoldUnits() {
        return soldUnits;
    }

    public void setSoldUnits(long soldUnits) {
        this.soldUnits = soldUnits;
    }

    public long getDamagedUnits() {
        return damagedUnits;
    }

    public void setDamagedUnits(long damagedUnits) {
        this.damagedUnits = damagedUnits;
    }

    public long getUnitsUnderInspection() {
        return unitsUnderInspection;
    }

    public void setUnitsUnderInspection(long unitsUnderInspection) {
        this.unitsUnderInspection = unitsUnderInspection;
    }

    public long getUnitsUnderRefurbishment() {
        return unitsUnderRefurbishment;
    }

    public void setUnitsUnderRefurbishment(long unitsUnderRefurbishment) {
        this.unitsUnderRefurbishment = unitsUnderRefurbishment;
    }

    public long getQuarantinedUnits() {
        return quarantinedUnits;
    }

    public void setQuarantinedUnits(long quarantinedUnits) {
        this.quarantinedUnits = quarantinedUnits;
    }

    public long getTotalRefurbishmentJobs() {
        return totalRefurbishmentJobs;
    }

    public void setTotalRefurbishmentJobs(long totalRefurbishmentJobs) {
        this.totalRefurbishmentJobs = totalRefurbishmentJobs;
    }

    public long getPendingRefurbishmentJobs() {
        return pendingRefurbishmentJobs;
    }

    public void setPendingRefurbishmentJobs(long pendingRefurbishmentJobs) {
        this.pendingRefurbishmentJobs = pendingRefurbishmentJobs;
    }

    public long getInProgressRefurbishmentJobs() {
        return inProgressRefurbishmentJobs;
    }

    public void setInProgressRefurbishmentJobs(long inProgressRefurbishmentJobs) {
        this.inProgressRefurbishmentJobs = inProgressRefurbishmentJobs;
    }

    public long getCompletedRefurbishmentJobs() {
        return completedRefurbishmentJobs;
    }

    public void setCompletedRefurbishmentJobs(long completedRefurbishmentJobs) {
        this.completedRefurbishmentJobs = completedRefurbishmentJobs;
    }

    public long getFailedRefurbishmentJobs() {
        return failedRefurbishmentJobs;
    }

    public void setFailedRefurbishmentJobs(long failedRefurbishmentJobs) {
        this.failedRefurbishmentJobs = failedRefurbishmentJobs;
    }

    public long getCancelledRefurbishmentJobs() {
        return cancelledRefurbishmentJobs;
    }

    public void setCancelledRefurbishmentJobs(long cancelledRefurbishmentJobs) {
        this.cancelledRefurbishmentJobs = cancelledRefurbishmentJobs;
    }
}
