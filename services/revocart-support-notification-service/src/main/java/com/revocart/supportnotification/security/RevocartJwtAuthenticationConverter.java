package com.revocart.supportnotification.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Maps RevoCart JWT claims to Spring Security authorities.
 * Public roles (ADMIN, BUYER) become ROLE_* authorities and permission codes are preserved.
 */
public class RevocartJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();
        extract(jwt.getClaim("roles")).stream()
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role.toUpperCase()))
                .forEach(authorities::add);
        extract(jwt.getClaim("permissions")).stream()
                .map(SimpleGrantedAuthority::new)
                .forEach(authorities::add);
        String subject = jwt.getSubject() != null ? jwt.getSubject() : "unknown";
        return new JwtAuthenticationToken(jwt, authorities, subject);
    }

    private Set<String> extract(Object value) {
        Set<String> result = new LinkedHashSet<>();
        if (value instanceof Collection<?> items) {
            for (Object item : items) {
                if (item != null && !item.toString().isBlank()) {
                    result.add(item.toString().trim());
                }
            }
        }
        return result;
    }
}