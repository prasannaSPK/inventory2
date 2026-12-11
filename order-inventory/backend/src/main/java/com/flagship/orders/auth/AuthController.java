package com.flagship.orders.auth;

import com.flagship.orders.auth.AuthDtos.LoginRequest;
import com.flagship.orders.auth.AuthDtos.RegisterRequest;
import com.flagship.orders.auth.AuthDtos.TokenResponse;
import com.flagship.orders.auth.AuthDtos.UserDto;
import com.flagship.orders.error.ApiException;
import com.flagship.orders.security.CurrentUser;
import com.flagship.orders.security.JwtService;
import com.flagship.orders.user.AppUser;
import com.flagship.orders.user.Role;
import com.flagship.orders.user.UserRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth")
public class AuthController {

    static final String REFRESH_COOKIE = "refresh_token";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final boolean secureCookie;

    public AuthController(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService,
                          @Value("${app.cookie.secure:false}") boolean secureCookie) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.secureCookie = secureCookie;
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest req) {
        AppUser user = users.findByEmailIgnoreCase(req.email())
                .filter(u -> passwordEncoder.matches(req.password(), u.getPasswordHash()))
                // Same message for unknown user and wrong password: no account enumeration.
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                        "Invalid email or password", null));
        return issueTokens(user, HttpStatus.OK);
    }

    @PostMapping("/register")
    @Transactional
    public ResponseEntity<TokenResponse> register(@Valid @RequestBody RegisterRequest req) {
        if (users.existsByEmailIgnoreCase(req.email())) {
            throw ApiException.conflict("EMAIL_TAKEN", "Email is already registered", null);
        }
        // Self-registration can only ever create CUSTOMER accounts.
        AppUser user = users.save(new AppUser(req.email().toLowerCase(), passwordEncoder.encode(req.password()),
                req.fullName(), Role.CUSTOMER));
        return issueTokens(user, HttpStatus.CREATED);
    }

    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String token) {
        if (token == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Missing refresh token", null);
        }
        try {
            long userId = jwtService.parseRefreshToken(token);
            AppUser user = users.findById(userId).orElseThrow(() ->
                    new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Unknown user", null));
            return issueTokens(user, HttpStatus.OK);
        } catch (JwtException e) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Invalid refresh token", null);
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO).toString())
                .build();
    }

    @GetMapping("/me")
    public UserDto me(@AuthenticationPrincipal Jwt jwt) {
        AppUser user = users.findById(CurrentUser.id(jwt)).orElseThrow(() -> ApiException.notFound("User", jwt.getSubject()));
        return toDto(user);
    }

    private ResponseEntity<TokenResponse> issueTokens(AppUser user, HttpStatus status) {
        String access = jwtService.createAccessToken(user);
        String refresh = jwtService.createRefreshToken(user);
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, refreshCookie(refresh, Duration.ofDays(7)).toString())
                .body(new TokenResponse(access, "Bearer", jwtService.accessTokenTtlSeconds(), toDto(user)));
    }

    private ResponseCookie refreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Strict")
                .path("/api/auth")
                .maxAge(maxAge)
                .build();
    }

    static UserDto toDto(AppUser u) {
        return new UserDto(u.getId(), u.getEmail(), u.getFullName(), u.getRole().name());
    }
}
