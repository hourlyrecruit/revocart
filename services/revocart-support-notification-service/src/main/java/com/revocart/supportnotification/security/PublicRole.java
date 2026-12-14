package com.revocart.supportnotification.security;

/**
 * Approved public application roles in RevoCart.
 * Workforce functions (technicians, support agents, warehouse/store/quality staff)
 * are internal staff identities with scoped permissions, not public roles.
 */
public enum PublicRole {
    ADMIN,
    BUYER,
    PARTNER
}
