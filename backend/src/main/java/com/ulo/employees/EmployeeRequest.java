package com.ulo.employees;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record EmployeeRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 150, message = "Name must not exceed 150 characters")
        String name,

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        @Size(max = 255, message = "Email must not exceed 255 characters")
        String email,

        @Size(max = 100, message = "GitHub username must not exceed 100 characters")
        String githubUsername,

        @Size(max = 100, message = "Discord ID must not exceed 100 characters")
        String discordId,

        @NotBlank(message = "Department is required")
        @Size(max = 100, message = "Department must not exceed 100 characters")
        String department,

        @NotBlank(message = "Job role is required")
        @Size(max = 100, message = "Job role must not exceed 100 characters")
        String jobRole,

        @NotNull(message = "Employment type is required")
        EmploymentType employmentType,

        @NotBlank(message = "Location is required")
        @Size(max = 150, message = "Location must not exceed 150 characters")
        String location,

        Long managerId,

        LocalDate startDate,

        LocalDate expiryDate
) {
}
