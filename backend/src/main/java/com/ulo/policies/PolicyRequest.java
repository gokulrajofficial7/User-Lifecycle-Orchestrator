package com.ulo.policies;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = false)
public record PolicyRequest(
        @NotBlank(message = "Policy name is required")
        @Size(max = 150, message = "Policy name must not exceed 150 characters")
        String name,

        @NotNull(message = "Trigger is required")
        PolicyTrigger trigger,

        @Valid
        PolicyConditions conditions,

        @NotEmpty(message = "At least one action is required")
        @Valid
        List<PolicyAction> actions,

        Boolean requiresApproval,

        @Size(max = 50, message = "Approver must not exceed 50 characters")
        String approver,

        @Min(value = 1, message = "Default expiry days must be at least 1")
        Integer defaultExpiryDays,

        @NotNull(message = "Priority is required")
        @Min(value = 0, message = "Priority must be non-negative")
        Integer priority,

        Boolean enabled,

        Long version
) {
}
