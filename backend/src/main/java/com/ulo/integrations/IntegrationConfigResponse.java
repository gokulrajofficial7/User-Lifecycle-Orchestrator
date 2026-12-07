package com.ulo.integrations;

import com.ulo.policies.PolicyApp;

import java.time.Instant;
import java.util.List;

public record IntegrationConfigResponse(
        PolicyApp systemName,
        boolean enabled,
        String baseUrl,
        boolean configuredViaEnv,
        String executionMode,
        IntegrationHealthStatus healthStatus,
        Instant lastHealthCheckAt,
        String lastError,
        List<String> capabilities
) {
}
