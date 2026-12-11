package com.flagship.support.user;

import com.flagship.support.error.ApiException;
import com.flagship.support.org.OrganizationRepository;
import com.flagship.support.security.AuthUser;
import com.flagship.support.security.CurrentUser;
import com.flagship.support.user.UserDtos.CreateUserRequest;
import com.flagship.support.user.UserDtos.UserDto;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.EnumSet;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Users")
public class UserController {

    private final UserRepository users;
    private final OrganizationRepository orgs;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUser currentUser;

    public UserController(UserRepository users, OrganizationRepository orgs, PasswordEncoder passwordEncoder,
                          CurrentUser currentUser) {
        this.users = users;
        this.orgs = orgs;
        this.passwordEncoder = passwordEncoder;
        this.currentUser = currentUser;
    }

    /** Staff directory of the caller's org (used for the assignee picker). */
    @GetMapping("/api/users")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    @Transactional(readOnly = true)
    public List<UserDto> list(@RequestParam(defaultValue = "false") boolean staffOnly) {
        AuthUser me = currentUser.get();
        List<User> result = staffOnly
                ? users.findByOrganizationIdAndRoleInOrderByFullName(me.orgId(), EnumSet.of(Role.ADMIN, Role.AGENT))
                : users.findByOrganizationIdOrderByFullName(me.orgId());
        return result.stream().map(UserDto::from).toList();
    }

    @PostMapping("/api/admin/users")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public UserDto create(@Valid @RequestBody CreateUserRequest req) {
        AuthUser me = currentUser.get();
        if (users.existsByEmailIgnoreCase(req.email())) {
            throw ApiException.conflict("EMAIL_TAKEN", "Email is already registered", null);
        }
        var org = orgs.getReferenceById(me.orgId()); // tenant from the token, never from the body
        return UserDto.from(users.save(new User(org, req.email().toLowerCase(),
                passwordEncoder.encode(req.password()), req.fullName(), req.role())));
    }
}
