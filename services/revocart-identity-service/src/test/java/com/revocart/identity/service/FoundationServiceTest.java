package com.revocart.identity.service;

import com.revocart.identity.security.PublicRole;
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
