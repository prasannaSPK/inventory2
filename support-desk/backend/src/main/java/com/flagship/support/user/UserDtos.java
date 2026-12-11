package com.flagship.support.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class UserDtos {
    private UserDtos() {
    }

    public record UserDto(Long id, String email, String fullName, String role, boolean active) {
        public static UserDto from(User u) {
            return new UserDto(u.getId(), u.getEmail(), u.getFullName(), u.getRole().name(), u.isActive());
        }
    }

    public record UserRef(Long id, String fullName) {
        public static UserRef from(User u) {
            return u == null ? null : new UserRef(u.getId(), u.getFullName());
        }
    }

    /** Note: no orgId field - new users are always created in the admin's own organisation. */
    public record CreateUserRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(max = 120) String fullName,
            @NotNull Role role) {
    }
}
