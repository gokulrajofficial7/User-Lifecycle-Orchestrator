package com.ulo.grants;

import com.ulo.policies.PolicyApp;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DirectGrantRequest(
        @NotNull(message = "Employee ID is required.")
        Long employeeId,
        @NotNull(message = "Target system is required.")
        PolicyApp targetSystem,
        @NotBlank(message = "Entitlement key is required.")
        @Size(max = 120, message = "Entitlement key must be at most 120 characters.")
        String entitlementKey,
        @NotBlank(message = "Business justification is required.")
        @Size(max = 500, message = "Reason must be at most 500 characters.")
        String reason
) {
}
