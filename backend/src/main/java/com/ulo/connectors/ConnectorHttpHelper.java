package com.ulo.connectors;

import com.ulo.integrations.IntegrationHealthStatus;
import com.ulo.provisioning.ConnectorOutcome;
import org.springframework.web.client.RestClientResponseException;

public final class ConnectorHttpHelper {

    private ConnectorHttpHelper() {
    }

    public static ConnectorOutcome mapHttpError(String provider, RestClientResponseException ex) {
        int code = ex.getStatusCode().value();
        String sanitized = provider + " HTTP " + code + ": " + ex.getStatusText();
        if (code == 429 || code >= 500) {
            return ConnectorOutcome.transientError("HTTP_" + code, sanitized);
        }
        return ConnectorOutcome.permanentError("HTTP_" + code, sanitized);
    }

    public static ConnectorTestResult mapTestError(String provider, Exception ex) {
        if (ex instanceof RestClientResponseException rce) {
            int code = rce.getStatusCode().value();
            return new ConnectorTestResult(
                    IntegrationHealthStatus.ERROR,
                    provider + " returned HTTP " + code + " (" + rce.getStatusText() + ")"
            );
        }
        return new ConnectorTestResult(
                IntegrationHealthStatus.UNREACHABLE,
                provider + " unreachable: " + ex.getClass().getSimpleName()
        );
    }
}
