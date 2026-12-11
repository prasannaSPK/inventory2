package com.flagship.support.security;

import com.flagship.support.user.Role;

/** The authenticated caller. {@code orgId} is the tenant boundary for every query. */
public record AuthUser(long userId, long orgId, Role role, String name) {

    public boolean isStaff() {
        return role == Role.ADMIN || role == Role.AGENT;
    }

    public boolean isCustomer() {
        return role == Role.CUSTOMER;
    }
}
