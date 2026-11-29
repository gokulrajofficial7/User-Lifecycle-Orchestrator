package com.ulo.policies;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotNull;

@JsonIgnoreProperties(ignoreUnknown = false)
public record PolicyCondition(
        @NotNull(message = "Condition field is required")
        PolicyField field,

        @NotNull(message = "Condition operator is required")
        PolicyOperator op,

        @NotNull(message = "Condition value is required")
        JsonNode value
) {
}
