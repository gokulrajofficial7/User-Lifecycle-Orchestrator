package com.ulo.users;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);

    boolean existsByEmailIgnoreCase(String email);

    List<User> findAllByRoleOrderByNameAsc(Role role);

    long countByRoleAndActiveTrueAndAccountSecurityStatus(Role role, AccountSecurityStatus accountSecurityStatus);
}
