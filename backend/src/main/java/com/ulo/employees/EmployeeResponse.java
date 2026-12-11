package com.ulo.employees;

import com.ulo.users.AccountSecurityStatus;
import com.ulo.users.User;

import java.time.Instant;
import java.time.LocalDate;

public record EmployeeResponse(
        Long id,
        String name,
        String email,
        String githubUsername,
        String discordId,
        String department,
        String jobRole,
        EmploymentType employmentType,
        String location,
        Long managerId,
        String managerName,
        String status,
        LocalDate startDate,
        LocalDate expiryDate,
        String employeeCode,
        Instant updatedAt,
        AccountSecurityStatus accountSecurityStatus,
        Instant suspendedAt,
        String suspendedByName,
        String suspensionReason,
        Instant reactivatedAt,
        String reactivatedByName,
        String reactivationReason
) {
    public static EmployeeResponse from(Employee employee) {
        User manager = employee.getManager();
        return new EmployeeResponse(
                employee.getId(),
                employee.getName(),
                employee.getEmail(),
                employee.getGithubUsername(),
                employee.getDiscordId(),
                employee.getDepartment(),
                employee.getJobRole(),
                employee.getEmploymentType(),
                employee.getLocation(),
                manager != null ? manager.getId() : null,
                manager != null ? manager.getName() : null,
                employee.getStatus().name(),
                employee.getStartDate(),
                employee.getExpiryDate(),
                employee.getEmployeeCode(),
                employee.getUpdatedAt(),
                employee.getAccountSecurityStatus(),
                employee.getSuspendedAt(),
                employee.getSuspendedByName(),
                employee.getSuspensionReason(),
                employee.getReactivatedAt(),
                employee.getReactivatedByName(),
                employee.getReactivationReason()
        );
    }
}
