package com.ulo.connectors;

import com.ulo.employees.Employee;
import com.ulo.integrations.IntegrationConfig;
import com.ulo.integrations.IntegrationHealthStatus;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.provisioning.ConnectorOutcome;
import com.ulo.provisioning.ProvisioningTask;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

@Component
public class SlackConnector implements SystemConnector {

    private final ConnectorProperties properties;
    private final RestClient.Builder restClientBuilder;

    public SlackConnector(ConnectorProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClientBuilder = restClientBuilder;
    }

    @Override
    public PolicyApp system() {
        return PolicyApp.SLACK;
    }

    @Override
    public List<String> supportedCapabilities() {
        return List.of("NOTIFY");
    }

    @Override
    public boolean isConfigured() {
        return properties.getSlackBotToken() != null && !properties.getSlackBotToken().isBlank();
    }

    @Override
    public ConnectorTestResult testConnection(IntegrationConfig config) {
        if (!isConfigured()) {
            return new ConnectorTestResult(
                    IntegrationHealthStatus.UNCONFIGURED,
                    "SLACK_BOT_TOKEN environment variable is required"
            );
        }
        try {
            RestClient client = clientFor(config);
            client.post()
                    .uri("/auth.test")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getSlackBotToken())
                    .retrieve()
                    .toBodilessEntity();
            return new ConnectorTestResult(IntegrationHealthStatus.HEALTHY, "Slack workspace verified");
        } catch (Exception ex) {
            return ConnectorHttpHelper.mapTestError("Slack", ex);
        }
    }

    @Override
    public ConnectorOutcome execute(ProvisioningTask task, Employee employee, IntegrationConfig config) {
        if (!isConfigured()) {
            return ConnectorOutcome.permanentError("UNCONFIGURED", "Slack credentials are not configured");
        }
        if (task.getOperation() != PolicyActionType.NOTIFY) {
            return ConnectorOutcome.permanentError("UNSUPPORTED_OP", "Unsupported Slack operation: " + task.getOperation());
        }
        try {
            RestClient client = clientFor(config);
            client.post()
                    .uri("/chat.postMessage")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getSlackBotToken())
                    .body(Map.of(
                            "channel", task.getEntitlementKey(),
                            "text", "Lifecycle update for " + employee.getName() + " (" + employee.getEmail() + ")"
                    ))
                    .retrieve()
                    .toBodilessEntity();
            return ConnectorOutcome.ok(task.getEntitlementKey());
        } catch (RestClientResponseException ex) {
            return ConnectorHttpHelper.mapHttpError("Slack", ex);
        } catch (Exception ex) {
            return ConnectorOutcome.transientError("NETWORK_ERROR", "Slack request failed: " + ex.getClass().getSimpleName());
        }
    }

    private RestClient clientFor(IntegrationConfig config) {
        String base = (config != null && config.getBaseUrl() != null && !config.getBaseUrl().isBlank())
                ? config.getBaseUrl().trim()
                : properties.getSlackApiBase();
        return restClientBuilder.clone().baseUrl(base).build();
    }
}
