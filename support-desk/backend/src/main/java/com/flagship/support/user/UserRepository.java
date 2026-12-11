package com.flagship.support.user;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    /** Tenant-scoped lookup: a user id from another org behaves exactly like a non-existent id. */
    Optional<User> findByIdAndOrganizationId(Long id, Long orgId);

    List<User> findByOrganizationIdAndRoleInOrderByFullName(Long orgId, Collection<Role> roles);

    List<User> findByOrganizationIdOrderByFullName(Long orgId);
}
