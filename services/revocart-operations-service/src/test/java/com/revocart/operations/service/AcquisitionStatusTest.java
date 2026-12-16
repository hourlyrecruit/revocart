package com.revocart.operations.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AcquisitionStatusTest {

    @Test
    void acquisitionWorkflowRequiresSequentialApprovedSteps() {
        assertThat(AcquisitionStatus.canTransition(AcquisitionStatus.SUBMITTED,
                AcquisitionStatus.UNDER_REVIEW)).isTrue();
        assertThat(AcquisitionStatus.canTransition(AcquisitionStatus.SUBMITTED,
                AcquisitionStatus.OFFER_MADE)).isFalse();
        assertThat(AcquisitionStatus.canTransition(AcquisitionStatus.VISIT_SCHEDULED,
                AcquisitionStatus.INSPECTION_IN_PROGRESS)).isTrue();
        assertThat(AcquisitionStatus.canTransition(AcquisitionStatus.INSPECTION_COMPLETED,
                AcquisitionStatus.OFFER_MADE)).isTrue();
        assertThat(AcquisitionStatus.canTransition(AcquisitionStatus.OFFER_MADE,
                AcquisitionStatus.CUSTOMER_ACCEPTED)).isTrue();
        assertThat(AcquisitionStatus.canTransition(AcquisitionStatus.OFFER_MADE,
                AcquisitionStatus.DEVICE_COLLECTED)).isFalse();
        assertThat(AcquisitionStatus.canTransition(AcquisitionStatus.CUSTOMER_ACCEPTED,
                AcquisitionStatus.DEVICE_COLLECTED)).isTrue();
        assertThat(AcquisitionStatus.canTransition(AcquisitionStatus.DEVICE_COLLECTED,
                AcquisitionStatus.PAYMENT_PENDING)).isTrue();
        assertThat(AcquisitionStatus.canTransition(AcquisitionStatus.PAYMENT_PENDING,
                AcquisitionStatus.PAYMENT_COMPLETED)).isTrue();
        assertThat(AcquisitionStatus.canTransition(AcquisitionStatus.PAYMENT_COMPLETED,
                AcquisitionStatus.COMPLETED)).isTrue();
        assertThat(AcquisitionStatus.canTransition(AcquisitionStatus.COMPLETED,
                AcquisitionStatus.PAYMENT_PENDING)).isFalse();
    }

    @Test
    void customersCanOnlyCancelBeforeAcceptanceAndCollection() {
        assertThat(AcquisitionStatus.canCustomerCancel(AcquisitionStatus.SUBMITTED)).isTrue();
        assertThat(AcquisitionStatus.canCustomerCancel(AcquisitionStatus.OFFER_MADE)).isTrue();
        assertThat(AcquisitionStatus.canCustomerCancel(AcquisitionStatus.CUSTOMER_ACCEPTED)).isFalse();
        assertThat(AcquisitionStatus.canCustomerCancel(AcquisitionStatus.DEVICE_COLLECTED)).isFalse();
        assertThat(AcquisitionStatus.canCustomerCancel(AcquisitionStatus.COMPLETED)).isFalse();
    }

    @Test
    void terminalStatusesHaveNoFurtherTransitions() {
        assertThat(AcquisitionStatus.isTerminal(AcquisitionStatus.COMPLETED)).isTrue();
        assertThat(AcquisitionStatus.isTerminal(AcquisitionStatus.REJECTED)).isTrue();
        assertThat(AcquisitionStatus.isTerminal(AcquisitionStatus.CUSTOMER_CANCELLED)).isTrue();
        assertThat(AcquisitionStatus.isTerminal(AcquisitionStatus.OFFER_DECLINED)).isTrue();
        assertThat(AcquisitionStatus.isTerminal(AcquisitionStatus.INSPECTION_FAILED)).isTrue();
        assertThat(AcquisitionStatus.isTerminal(AcquisitionStatus.PAYMENT_PENDING)).isFalse();
    }
}
