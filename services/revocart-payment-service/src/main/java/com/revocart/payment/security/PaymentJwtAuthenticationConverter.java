package com.revocart.payment.security;
import org.springframework.core.convert.converter.Converter; import org.springframework.security.authentication.AbstractAuthenticationToken; import org.springframework.security.core.GrantedAuthority; import org.springframework.security.core.authority.SimpleGrantedAuthority; import org.springframework.security.oauth2.jwt.Jwt; import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken; import java.util.*;
/** Maps the exact roles[] and permissions[] claims issued by RevoCart M01 Identity. */
public class PaymentJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {
 @Override public AbstractAuthenticationToken convert(Jwt jwt){Set<GrantedAuthority> authorities=new LinkedHashSet<>();extract(jwt.getClaim("roles")).forEach(role->authorities.add(new SimpleGrantedAuthority("ROLE_"+role.toUpperCase(Locale.ROOT))));extract(jwt.getClaim("permissions")).forEach(permission->authorities.add(new SimpleGrantedAuthority(permission)));return new JwtAuthenticationToken(jwt,authorities,jwt.getSubject()==null?"unknown":jwt.getSubject());}
 private Set<String> extract(Object value){Set<String> result=new LinkedHashSet<>();if(value instanceof Collection<?> items)for(Object item:items)if(item!=null&&!item.toString().isBlank())result.add(item.toString().trim());return result;}
}
