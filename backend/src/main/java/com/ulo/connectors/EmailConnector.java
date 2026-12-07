package com.ulo.connectors;

import com.ulo.auth.RecoveryEmailService;
import com.ulo.employees.Employee;
import com.ulo.integrations.IntegrationConfig;
import com.ulo.integrations.IntegrationHealthStatus;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.provisioning.ConnectorOutcome;
import com.ulo.provisioning.ProvisioningTask;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

@Component
public class EmailConnector implements SystemConnector {

    private final ConnectorProperties properties;
    private final RestClient.Builder restClientBuilder;
    @Autowired(required = false)
    private RecoveryEmailService recoveryEmailService;

    public EmailConnector(ConnectorProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClientBuilder = restClientBuilder;
    }

    @Override
    public PolicyApp system() {
        return PolicyApp.EMAIL;
    }

    @Override
    public List<String> supportedCapabilities() {
        return List.of("SEND_EMAIL");
    }

    @Override
    public boolean isConfigured() {
        boolean resendConfigured = properties.getEmailApiKey() != null && !properties.getEmailApiKey().isBlank()
                && properties.getEmailFrom() != null && !properties.getEmailFrom().isBlank();
        boolean smtpConfigured = recoveryEmailService != null && recoveryEmailService.isConfigured();
        return resendConfigured || smtpConfigured;
    }

    @Override
    public ConnectorTestResult testConnection(IntegrationConfig config) {
        if (!isConfigured()) {
            return new ConnectorTestResult(
                    IntegrationHealthStatus.UNCONFIGURED,
                    "Configure MAIL_MODE=smtp (Gmail) / MAIL_MODE=mailpit, or EMAIL_API_KEY and EMAIL_FROM"
            );
        }
        if (recoveryEmailService != null && recoveryEmailService.isConfigured()) {
            return new ConnectorTestResult(IntegrationHealthStatus.HEALTHY, "SMTP email delivery is configured");
        }
        try {
            RestClient client = clientFor(config);
            client.get()
                    .uri("/domains")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getEmailApiKey())
                    .retrieve()
                    .toBodilessEntity();
            return new ConnectorTestResult(IntegrationHealthStatus.HEALTHY, "Email provider verified");
        } catch (Exception ex) {
            return ConnectorHttpHelper.mapTestError("Email", ex);
        }
    }

    @Override
    public ConnectorOutcome execute(ProvisioningTask task, Employee employee, IntegrationConfig config) {
        if (!isConfigured()) {
            return ConnectorOutcome.permanentError("UNCONFIGURED", "Email credentials are not configured");
        }
        if (task.getOperation() != PolicyActionType.SEND_EMAIL) {
            return ConnectorOutcome.permanentError("UNSUPPORTED_OP", "Unsupported Email operation: " + task.getOperation());
        }
        if (recoveryEmailService != null && recoveryEmailService.isConfigured()) {
            boolean sent = recoveryEmailService.sendLifecycleEmail(
                    employee.getEmail(),
                    "Orchestrator lifecycle notification (" + task.getEntitlementKey() + ")",
                    "Lifecycle Update for " + employee.getName(),
                    "Hello " + employee.getName() + ", a lifecycle action (" + task.getEntitlementKey() + ") has been processed for your TechNova account."
            );
            return sent
                    ? ConnectorOutcome.ok(employee.getEmail())
                    : ConnectorOutcome.transientError("SMTP_ERROR", "SMTP email delivery failed");
        }
        try {
            RestClient client = clientFor(config);
            client.post()
                    .uri("/emails")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getEmailApiKey())
                    .body(Map.of(
                            "from", properties.getEmailFrom(),
                            "to", List.of(employee.getEmail()),
                            "subject", "Orchestrator lifecycle notification (" + task.getEntitlementKey() + ")",
                            "text", "Hello " + employee.getName() + ", a lifecycle action (" + task.getEntitlementKey() + ") has been processed."
                    ))
                    .retrieve()
                    .toBodilessEntity();
            return ConnectorOutcome.ok(employee.getEmail());
        } catch (RestClientResponseException ex) {
            return ConnectorHttpHelper.mapHttpError("Email", ex);
        } catch (Exception ex) {
            return ConnectorOutcome.transientError("NETWORK_ERROR", "Email request failed: " + ex.getClass().getSimpleName());
        }
    }

    private RestClient clientFor(IntegrationConfig config) {
        String base = (config != null && config.getBaseUrl() != null && !config.getBaseUrl().isBlank())
                ? config.getBaseUrl().trim()
                : properties.getEmailApiBase();
        return restClientBuilder.clone().baseUrl(base).build();
    }
}
