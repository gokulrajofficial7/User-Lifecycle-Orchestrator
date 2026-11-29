package com.ulo.connectors;

import com.ulo.integrations.IntegrationHealthStatus;

public record ConnectorTestResult(
        IntegrationHealthStatus status,
        String message
) {
}
