package com.flagship.support.security;

import com.flagship.support.user.Role;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** Resolves the caller (and thus the tenant) ONLY from the validated JWT - never from request input. */
@Component
public class CurrentUser {

    public AuthUser get() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!(auth instanceof JwtAuthenticationToken token)) {
            throw new AuthenticationCredentialsNotFoundException("Not authenticated");
        }
        var jwt = token.getToken();
        Role role = Role.valueOf(token.getAuthorities().iterator().next().getAuthority().substring("ROLE_".length()));
        return new AuthUser(Long.parseLong(jwt.getSubject()),
                Long.parseLong(String.valueOf(jwt.getClaims().get(JwtService.ORG_CLAIM))),
                role, jwt.getClaimAsString("name"));
    }
}
