package com.flagship.support.security;

import com.flagship.support.user.User;
import java.security.KeyPair;
import java.time.Instant;
import java.util.List;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    public static final String ORG_CLAIM = "org";

    private final JwtEncoder encoder;
    private final JwtProperties props;
    private final JwtDecoder refreshDecoder;

    public JwtService(JwtEncoder encoder, JwtProperties props, KeyPair keyPair) {
        this.encoder = encoder;
        this.props = props;
        this.refreshDecoder = JwtConfig.buildDecoder(keyPair, props, "refresh");
    }

    public String createAccessToken(User user) {
        Instant now = Instant.now();
        return encode(accessClaims(user, now, now.plus(props.accessTokenTtl())).build());
    }

    /** Exposed for tests (e.g. minting expired tokens). */
    public JwtClaimsSet.Builder accessClaims(User user, Instant issuedAt, Instant expiresAt) {
        return JwtClaimsSet.builder()
                .issuer(props.issuer())
                .subject(String.valueOf(user.getId()))
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim(ORG_CLAIM, user.getOrganization().getId())
                .claim("orgName", user.getOrganization().getName())
                .claim("email", user.getEmail())
                .claim("name", user.getFullName())
                .claim("roles", List.of(user.getRole().name()))
                .claim(JwtConfig.TOKEN_TYPE_CLAIM, "access");
    }

    public String createRefreshToken(User user) {
        Instant now = Instant.now();
        return encode(JwtClaimsSet.builder()
                .issuer(props.issuer())
                .subject(String.valueOf(user.getId()))
                .issuedAt(now)
                .expiresAt(now.plus(props.refreshTokenTtl()))
                .claim(ORG_CLAIM, user.getOrganization().getId())
                .claim(JwtConfig.TOKEN_TYPE_CLAIM, "refresh")
                .build());
    }

    public long parseRefreshToken(String token) {
        return Long.parseLong(refreshDecoder.decode(token).getSubject());
    }

    public long accessTokenTtlSeconds() {
        return props.accessTokenTtl().toSeconds();
    }

    public String encode(JwtClaimsSet claims) {
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
                .getTokenValue();
    }
}
