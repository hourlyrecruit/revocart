package com.revocart.gateway.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class RevocartJwtAuthenticationConverterTest {

    private final RevocartJwtAuthenticationConverter converter = new RevocartJwtAuthenticationConverter();

    @Test
    void extractsOnlyApprovedPublicRolesAndGranularPermissions() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("user-99")
                .claim("roles", List.of("BUYER", "PARTNER", "TECHNICIAN"))
                .claim("permissions", List.of("REPAIR_JOB_UPDATE", "ORDER_READ"))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();

        AbstractAuthenticationToken auth = converter.convert(jwt).block();
        assertThat(auth).isNotNull();
        assertThat(auth.getName()).isEqualTo("user-99");

        Set<String> authorities = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());

        assertThat(authorities).containsExactlyInAnyOrder(
                "ROLE_BUYER",
                "ROLE_PARTNER",
                "REPAIR_JOB_UPDATE",
                "ORDER_READ"
        );
    }
}
