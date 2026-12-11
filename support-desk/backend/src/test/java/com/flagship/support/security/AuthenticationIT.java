package com.flagship.support.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.flagship.support.support.AbstractIntegrationTest;
import com.flagship.support.user.User;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** Negative authentication tests: every malformed/forged/expired token must yield 401. */
class AuthenticationIT extends AbstractIntegrationTest {

    @Test
    void loginReturnsAccessTokenAndHttpOnlyRefreshCookie() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"agent@acme.test\",\"password\":\"Password123!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.orgName").value("Acme Corp"))
                .andExpect(cookie().httpOnly("refresh_token", true));
    }

    @Test
    void wrongPasswordIs401() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"agent@acme.test\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    @DisplayName("Missing token -> 401 problem+json")
    void missingToken() throws Exception {
        mvc.perform(get("/api/tickets"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void malformedToken() throws Exception {
        mvc.perform(get("/api/tickets").header("Authorization", "Bearer abc.def.ghi"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredToken() throws Exception {
        User u = users.findByEmailIgnoreCase("agent@acme.test").orElseThrow();
        Instant past = Instant.now().minus(Duration.ofHours(2));
        String expired = jwtService.encode(jwtService.accessClaims(u, past, past.plus(Duration.ofMinutes(30))).build());
        mvc.perform(get("/api/tickets").header("Authorization", bearer(expired)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Tampered org claim (payload edited, original signature kept) -> 401")
    void tamperedOrgClaim() throws Exception {
        String token = tokenFor("agent@acme.test");
        String[] parts = token.split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        long acme = jdbc.queryForObject("select id from organizations where slug='acme'", Long.class);
        long globex = jdbc.queryForObject("select id from organizations where slug='globex'", Long.class);
        String forgedPayload = payload.replace("\"org\":" + acme, "\"org\":" + globex);
        org.assertj.core.api.Assertions.assertThat(forgedPayload).isNotEqualTo(payload);
        String forged = parts[0] + "." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(forgedPayload.getBytes(StandardCharsets.UTF_8)) + "." + parts[2];

        mvc.perform(get("/api/tickets").header("Authorization", bearer(forged)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Validly signed token whose org claim doesn't match the user's org -> 401 (defence in depth)")
    void validSignatureButWrongOrgClaim() throws Exception {
        User acmeAgent = users.findByEmailIgnoreCase("agent@acme.test").orElseThrow();
        long globex = jdbc.queryForObject("select id from organizations where slug='globex'", Long.class);
        Instant now = Instant.now();
        String token = jwtService.encode(jwtService.accessClaims(acmeAgent, now, now.plusSeconds(600))
                .claim(JwtService.ORG_CLAIM, globex).build());
        mvc.perform(get("/api/tickets").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Token signed with an attacker's key -> 401")
    void tokenSignedWithForeignKey() throws Exception {
        var attackerKeys = RsaKeys.generate();
        long userId = userId("admin@acme.test");
        long acme = jdbc.queryForObject("select id from organizations where slug='acme'", Long.class);
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer("support-desk-service").subject(String.valueOf(userId))
                .claim("org", acme).claim("roles", List.of("ADMIN")).claim("token_type", "access")
                .issueTime(new Date()).expirationTime(Date.from(Instant.now().plusSeconds(600))).build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        jwt.sign(new RSASSASigner(attackerKeys.getPrivate()));

        mvc.perform(get("/api/tickets").header("Authorization", bearer(jwt.serialize())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Refresh token cannot be used as an access token -> 401")
    void refreshTokenRejectedAsAccessToken() throws Exception {
        String refresh = jwtService.createRefreshToken(users.findByEmailIgnoreCase("agent@acme.test").orElseThrow());
        mvc.perform(get("/api/tickets").header("Authorization", bearer(refresh)))
                .andExpect(status().isUnauthorized());
    }
}
