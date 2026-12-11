package com.flagship.support.security;

import com.flagship.support.user.User;
import com.flagship.support.user.UserRepository;
import java.util.List;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Runs after the signature/expiry/issuer checks. Defence in depth: the {@code org} claim must match
 * the user's organisation in the database and the user must still be active. Authorities come from
 * the DB role (source of truth), so a demoted/deactivated user loses access immediately.
 */
@Component
public class TenantJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserRepository users;

    public TenantJwtAuthenticationConverter(UserRepository users) {
        this.users = users;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        long userId;
        long orgId;
        try {
            userId = Long.parseLong(jwt.getSubject());
            orgId = Long.parseLong(String.valueOf(jwt.getClaims().get(JwtService.ORG_CLAIM)));
        } catch (RuntimeException e) {
            throw new InvalidBearerTokenException("Malformed subject or org claim");
        }
        User user = users.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new InvalidBearerTokenException("Unknown or inactive user"));
        if (!user.getOrganization().getId().equals(orgId)) {
            throw new InvalidBearerTokenException("Organisation claim does not match user");
        }
        var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
        return new JwtAuthenticationToken(jwt, authorities, jwt.getSubject());
    }
}
