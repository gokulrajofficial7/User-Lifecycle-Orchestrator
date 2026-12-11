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
public class GitHubConnector implements SystemConnector {

    private final ConnectorProperties properties;
    private final RestClient.Builder restClientBuilder;

    public GitHubConnector(ConnectorProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClientBuilder = restClientBuilder;
    }

    @Override
    public PolicyApp system() {
        return PolicyApp.GITHUB;
    }

    @Override
    public List<String> supportedCapabilities() {
        return List.of("ADD_TO_TEAM", "REMOVE_FROM_TEAM");
    }

    @Override
    public boolean isConfigured() {
        return properties.getGithubToken() != null && !properties.getGithubToken().isBlank()
                && properties.getGithubOrg() != null && !properties.getGithubOrg().isBlank();
    }

    @Override
    public ConnectorTestResult testConnection(IntegrationConfig config) {
        if (!isConfigured()) {
            return new ConnectorTestResult(
                    IntegrationHealthStatus.UNCONFIGURED,
                    "GITHUB_TOKEN and GITHUB_ORG environment variables are required"
            );
        }
        try {
            RestClient client = clientFor(config);
            client.get()
                    .uri("/orgs/{org}", properties.getGithubOrg())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getGithubToken())
                    .header(HttpHeaders.ACCEPT, "application/vnd.github+json")
                    .retrieve()
                    .toBodilessEntity();
            return new ConnectorTestResult(IntegrationHealthStatus.HEALTHY, "GitHub organization verified");
        } catch (Exception ex) {
            return ConnectorHttpHelper.mapTestError("GitHub", ex);
        }
    }

    @Override
    public ConnectorOutcome execute(ProvisioningTask task, Employee employee, IntegrationConfig config) {
        if (!isConfigured()) {
            return ConnectorOutcome.permanentError("UNCONFIGURED", "GitHub credentials are not configured");
        }
        if (employee.getGithubUsername() == null || employee.getGithubUsername().isBlank()) {
            return ConnectorOutcome.permanentError("MISSING_GITHUB_USERNAME", "Employee has no githubUsername");
        }
        RestClient client = clientFor(config);
        String teamSlug = task.getEntitlementKey();
        String username = employee.getGithubUsername().trim();

        try {
            if (task.getOperation() == PolicyActionType.ADD_TO_TEAM) {
                client.put()
                        .uri("/orgs/{org}/teams/{team}/memberships/{username}",
                                properties.getGithubOrg(), teamSlug, username)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getGithubToken())
                        .header(HttpHeaders.ACCEPT, "application/vnd.github+json")
                        .body(Map.of("role", "member"))
                        .retrieve()
                        .toBodilessEntity();
                return ConnectorOutcome.ok(username);
            }
            if (task.getOperation() == PolicyActionType.REMOVE_FROM_TEAM) {
                client.delete()
                        .uri("/orgs/{org}/teams/{team}/memberships/{username}",
                                properties.getGithubOrg(), teamSlug, username)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getGithubToken())
                        .header(HttpHeaders.ACCEPT, "application/vnd.github+json")
                        .retrieve()
                        .toBodilessEntity();
                return ConnectorOutcome.ok(username);
            }
            return ConnectorOutcome.permanentError("UNSUPPORTED_OP", "Unsupported GitHub operation: " + task.getOperation());
        } catch (RestClientResponseException ex) {
            return ConnectorHttpHelper.mapHttpError("GitHub", ex);
        } catch (Exception ex) {
            return ConnectorOutcome.transientError("NETWORK_ERROR", "GitHub request failed: " + ex.getClass().getSimpleName());
        }
    }

    @Override
    public boolean verifyEntitlementAbsent(ProvisioningTask task, Employee employee, IntegrationConfig config) {
        if (!isConfigured() || employee.getGithubUsername() == null || employee.getGithubUsername().isBlank()) {
            return false;
        }
        try {
            clientFor(config).get()
                    .uri("/orgs/{org}/teams/{team}/memberships/{username}",
                            properties.getGithubOrg(), task.getEntitlementKey(), employee.getGithubUsername().trim())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getGithubToken())
                    .header(HttpHeaders.ACCEPT, "application/vnd.github+json")
                    .retrieve()
                    .toBodilessEntity();
            return false; // Still present
        } catch (RestClientResponseException ex) {
            return ex.getStatusCode().value() == 404;
        } catch (Exception ex) {
            return false;
        }
    }

    @Override
    public boolean verifyEntitlementPresent(ProvisioningTask task, Employee employee, IntegrationConfig config) {
        if (!isConfigured() || employee.getGithubUsername() == null || employee.getGithubUsername().isBlank()) {
            return false;
        }
        try {
            clientFor(config).get()
                    .uri("/orgs/{org}/teams/{team}/memberships/{username}",
                            properties.getGithubOrg(), task.getEntitlementKey(), employee.getGithubUsername().trim())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getGithubToken())
                    .header(HttpHeaders.ACCEPT, "application/vnd.github+json")
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    private RestClient clientFor(IntegrationConfig config) {
        String base = (config != null && config.getBaseUrl() != null && !config.getBaseUrl().isBlank())
                ? config.getBaseUrl().trim()
                : properties.getGithubApiBase();
        return restClientBuilder.clone().baseUrl(base).build();
    }
}
