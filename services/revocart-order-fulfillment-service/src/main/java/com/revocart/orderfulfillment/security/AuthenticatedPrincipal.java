package com.revocart.orderfulfillment.security;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import java.util.*;

@Component
public class AuthenticatedPrincipal {
    public UUID userId(Authentication authentication) {
        if(authentication==null)return null;
        Object principal=authentication.getPrincipal();
        if(principal instanceof Jwt jwt){
            String sub=jwt.getSubject();
            if(sub==null)sub=jwt.hasClaim("userId")?jwt.getClaimAsString("userId"):null;
            if(sub!=null)try{return UUID.fromString(sub);}catch(Exception ignored){}
        }
        return null;
    }
    public boolean isStaff(Authentication authentication){
        if(authentication==null)return false;
        for(var authority:authentication.getAuthorities()){
            String a=authority.getAuthority();
            if(a.equals("ROLE_ADMIN")||a.startsWith("SCOPE_")&&a.contains("ORDER_READ")){}
            if(a.equals("ROLE_ADMIN")||a.equals("ADMIN"))return true;
            if(a.contains("ORDER_READ")||a.contains("ORDER_CANCEL")||a.contains("RETURN_APPROVE"))return true;
        }
        return false;
    }
    public boolean hasPermission(Authentication authentication,String permission){
        if(authentication==null)return false;
        for(var authority:authentication.getAuthorities()){
            String a=authority.getAuthority();
            if(a.equals(permission)||a.equals("ROLE_ADMIN")||a.equals(permission)||a.equals("SCOPE_"+permission))return true;
        }
        return false;
    }
}
