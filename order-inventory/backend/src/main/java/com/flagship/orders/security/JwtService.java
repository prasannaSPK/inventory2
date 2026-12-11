package com.flagship.orders.security;

import com.flagship.orders.user.AppUser;
import java.security.KeyPair;
import java.time.Instant;
import java.util.List;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private final JwtEncoder encoder;
    private final JwtProperties props;
    private final JwtDecoder refreshDecoder;

    public JwtService(JwtEncoder encoder, JwtProperties props, KeyPair keyPair) {
        this.encoder = encoder;
        this.props = props;
        this.refreshDecoder = JwtConfig.buildDecoder(keyPair, props, "refresh");
    }

    public String createAccessToken(AppUser user) {
        Instant now = Instant.now();
        return encode(JwtClaimsSet.builder()
                .issuer(props.issuer())
                .subject(String.valueOf(user.getId()))
                .issuedAt(now)
                .expiresAt(now.plus(props.accessTokenTtl()))
                .claim("email", user.getEmail())
                .claim("name", user.getFullName())
                .claim("roles", List.of(user.getRole().name()))
                .claim(JwtConfig.TOKEN_TYPE_CLAIM, "access")
                .build());
    }

    public String createRefreshToken(AppUser user) {
        Instant now = Instant.now();
        return encode(JwtClaimsSet.builder()
                .issuer(props.issuer())
                .subject(String.valueOf(user.getId()))
                .issuedAt(now)
                .expiresAt(now.plus(props.refreshTokenTtl()))
                .claim(JwtConfig.TOKEN_TYPE_CLAIM, "refresh")
                .build());
    }

    /** @return the user id contained in a valid refresh token; throws JwtException otherwise. */
    public long parseRefreshToken(String token) {
        Jwt jwt = refreshDecoder.decode(token);
        return Long.parseLong(jwt.getSubject());
    }

    public long accessTokenTtlSeconds() {
        return props.accessTokenTtl().toSeconds();
    }

    public String encode(JwtClaimsSet claims) {
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
