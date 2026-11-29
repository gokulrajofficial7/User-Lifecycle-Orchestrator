package com.ulo.auth;

import com.ulo.users.Role;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Reusable RBAC and manager-ownership authorization helper for @PreAuthorize expressions.
 */
@Component("accessControl")
public class AccessControlService {

    private final JdbcTemplate jdbcTemplate;

    public AccessControlService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean isHrAdmin(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            return false;
        }
        return principal.role() == Role.HR_ADMIN;
    }

    public boolean isManagerOfEmployee(Authentication authentication, Long employeeId) {
        if (authentication == null || employeeId == null
                || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            return false;
        }
        if (principal.role() == Role.HR_ADMIN) {
            return true;
        }
        if (principal.role() != Role.MANAGER) {
            return false;
        }
        List<Long> managerIds = jdbcTemplate.queryForList(
                "SELECT manager_id FROM employees WHERE id = ?",
                Long.class,
                employeeId
        );
        return !managerIds.isEmpty() && principal.id().equals(managerIds.get(0));
    }

    public boolean canAccessEmployee(UserPrincipal principal, Long employeeManagerId) {
        if (principal == null) {
            return false;
        }
        if (principal.role() == Role.HR_ADMIN) {
            return true;
        }
        return principal.role() == Role.MANAGER
                && employeeManagerId != null
                && principal.id().equals(employeeManagerId);
    }
}
