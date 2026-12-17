package com.revocart.reporting.service;

import com.revocart.reporting.security.PublicRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class FoundationServiceTest {

    @Test
    void approvedPublicRolesMatchSpecification() {
        assertThat(PublicRole.values())
                .containsExactlyInAnyOrder(PublicRole.ADMIN, PublicRole.BUYER, PublicRole.PARTNER);
    }
}
