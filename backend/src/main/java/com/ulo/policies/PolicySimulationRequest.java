package com.ulo.policies;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.ulo.employees.EmploymentType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

@JsonIgnoreProperties(ignoreUnknown = false)
public record PolicySimulationRequest(
        @NotNull(message = "Trigger is required")
        PolicyTrigger trigger,

        @NotNull(message = "Employee subject is required")
        @Valid
        Subject employee
) {
    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Subject(
            String department,
            String role,
            EmploymentType employmentType,
            String location
    ) {
    }
}
