package com.revocart.gateway.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import reactor.core.publisher.Mono;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Extracts RevoCart public roles (ADMIN, BUYER, PARTNER) and scoped workforce/admin
 * permissions from validated JWT claims without trusting client-supplied headers.
 */
public class RevocartJwtAuthenticationConverter implements Converter<Jwt, Mono<AbstractAuthenticationToken>> {

    private static final Set<String> ALLOWED_PUBLIC_ROLES = Set.of("ADMIN", "BUYER", "PARTNER");

    @Override
    public Mono<AbstractAuthenticationToken> convert(Jwt jwt) {
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();

        extractClaimStrings(jwt.getClaim("roles")).stream()
                .map(String::toUpperCase)
                .filter(ALLOWED_PUBLIC_ROLES::contains)
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .forEach(authorities::add);

        extractClaimStrings(jwt.getClaim("permissions")).stream()
                .map(SimpleGrantedAuthority::new)
                .forEach(authorities::add);

        String principalName = jwt.getSubject() != null ? jwt.getSubject() : "unknown";
        return Mono.just(new JwtAuthenticationToken(jwt, authorities, principalName));
    }

    private Set<String> extractClaimStrings(Object claimValue) {
        Set<String> values = new LinkedHashSet<>();
        if (claimValue instanceof Collection<?> items) {
            for (Object item : items) {
                if (item != null) {
                    String text = item.toString().trim();
                    if (!text.isEmpty()) {
                        values.add(text);
                    }
                }
            }
        } else if (claimValue instanceof String single && !single.isBlank()) {
            for (String token : single.split("[,\\s]+")) {
                if (!token.isBlank()) {
                    values.add(token.trim());
                }
            }
        }
        return values;
    }
}
