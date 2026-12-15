package com.revocart.identity.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class IdentityJwtAuthenticationConverterTest {

    private final IdentityJwtAuthenticationConverter converter = new IdentityJwtAuthenticationConverter();

    @Test
    void mapsRolesToPrefixedAuthoritiesAndKeepsPermissionsGranular() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("6f1c9b40-0000-0000-0000-000000000001")
                .claim("roles", List.of("ADMIN", "BUYER"))
                .claim("permissions", List.of("IDENTITY_STAFF_CREATE", "ORDER_READ"))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();

        Set<String> authorities = converter.convert(jwt).getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());

        assertThat(authorities).containsExactlyInAnyOrder(
                "ROLE_ADMIN",
                "ROLE_BUYER",
                "IDENTITY_STAFF_CREATE",
                "ORDER_READ"
        );
        assertThat(converter.convert(jwt).getName())
                .isEqualTo("6f1c9b40-0000-0000-0000-000000000001");
    }

    @Test
    void missingClaimsProduceNoAuthorities() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("subject-without-claims")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();

        assertThat(converter.convert(jwt).getAuthorities()).isEmpty();
    }
}
