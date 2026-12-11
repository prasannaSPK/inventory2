package com.flagship.support.auth;

import com.flagship.support.error.ApiException;
import com.flagship.support.security.CurrentUser;
import com.flagship.support.security.JwtService;
import com.flagship.support.user.User;
import com.flagship.support.user.UserRepository;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtException;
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

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {
    }

    public record MeDto(Long id, String email, String fullName, String role, Long orgId, String orgName) {
        static MeDto from(User u) {
            return new MeDto(u.getId(), u.getEmail(), u.getFullName(), u.getRole().name(),
                    u.getOrganization().getId(), u.getOrganization().getName());
        }
    }

    public record TokenResponse(String accessToken, String tokenType, long expiresIn, MeDto user) {
    }

    private static final String REFRESH_COOKIE = "refresh_token";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final CurrentUser currentUser;
    private final boolean secureCookie;

    public AuthController(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwtService,
                          CurrentUser currentUser, @Value("${app.cookie.secure:false}") boolean secureCookie) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.currentUser = currentUser;
        this.secureCookie = secureCookie;
    }

    @PostMapping("/login")
    @Transactional(readOnly = true)
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest req) {
        User user = users.findByEmailIgnoreCase(req.email())
                .filter(User::isActive)
                .filter(u -> passwordEncoder.matches(req.password(), u.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                        "Invalid email or password", null));
        return issue(user);
    }

    @PostMapping("/refresh")
    @Transactional(readOnly = true)
    public ResponseEntity<TokenResponse> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String token) {
        if (token == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Missing refresh token", null);
        }
        try {
            User user = users.findById(jwtService.parseRefreshToken(token)).filter(User::isActive)
                    .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Unknown user", null));
            return issue(user);
        } catch (JwtException e) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Invalid refresh token", null);
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString()).build();
    }

    @GetMapping("/me")
    @Transactional(readOnly = true)
    public MeDto me() {
        long id = currentUser.get().userId();
        return users.findById(id).map(MeDto::from).orElseThrow(() -> ApiException.notFound("User", id));
    }

    private ResponseEntity<TokenResponse> issue(User user) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(jwtService.createRefreshToken(user), Duration.ofDays(7)).toString())
                .body(new TokenResponse(jwtService.createAccessToken(user), "Bearer",
                        jwtService.accessTokenTtlSeconds(), MeDto.from(user)));
    }

    private ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value).httpOnly(true).secure(secureCookie)
                .sameSite("Strict").path("/api/auth").maxAge(maxAge).build();
    }
}
