package com.revocart.inventoryrefurb.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InventoryStatusTest {

    @Test
    void devicesAreOnlySellableWhenAvailable() {
        assertThat(InventoryStatus.isSellable(InventoryStatus.AVAILABLE)).isTrue();
        assertThat(InventoryStatus.isSellable(InventoryStatus.INTAKE_PENDING)).isFalse();
        assertThat(InventoryStatus.isSellable(InventoryStatus.REFURBISHMENT_REQUIRED)).isFalse();
        assertThat(InventoryStatus.isSellable(InventoryStatus.REFURB_IN_PROGRESS)).isFalse();
        assertThat(InventoryStatus.isSellable(InventoryStatus.QUALITY_APPROVAL)).isFalse();
        assertThat(InventoryStatus.isSellable(InventoryStatus.SCRAPPED)).isFalse();
    }

    @Test
    void lifecycleTransitionsRequireInspectionRefurbishmentAndQualityApproval() {
        assertThat(InventoryStatus.canTransition(InventoryStatus.INTAKE_PENDING,
                InventoryStatus.QUALITY_APPROVAL)).isTrue();
        assertThat(InventoryStatus.canTransition(InventoryStatus.INTAKE_PENDING,
                InventoryStatus.AVAILABLE)).isFalse();
        assertThat(InventoryStatus.canTransition(InventoryStatus.REFURBISHMENT_REQUIRED,
                InventoryStatus.REFURB_IN_PROGRESS)).isTrue();
        assertThat(InventoryStatus.canTransition(InventoryStatus.REFURB_IN_PROGRESS,
                InventoryStatus.QUALITY_APPROVAL)).isTrue();
        assertThat(InventoryStatus.canTransition(InventoryStatus.QUALITY_APPROVAL,
                InventoryStatus.AVAILABLE)).isTrue();
        assertThat(InventoryStatus.canTransition(InventoryStatus.AVAILABLE,
                InventoryStatus.INTAKE_PENDING)).isFalse();
        assertThat(InventoryStatus.canTransition(InventoryStatus.SCRAPPED,
                InventoryStatus.AVAILABLE)).isFalse();
    }
}
