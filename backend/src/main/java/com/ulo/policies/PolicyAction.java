package com.ulo.policies;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotNull;

import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = false)
public record PolicyAction(
        @NotNull(message = "Action app is required")
        PolicyApp app,

        @NotNull(message = "Action type is required")
        PolicyActionType type,

        Map<String, String> params
) {
}
