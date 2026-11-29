package com.ulo.integrations;

import jakarta.validation.constraints.Size;

import java.util.Map;

public record IntegrationConfigRequest(
        boolean enabled,

        @Size(max = 500, message = "Base URL must not exceed 500 characters")
        String baseUrl,

        Map<String, String> nonSecretSettings
) {
}
