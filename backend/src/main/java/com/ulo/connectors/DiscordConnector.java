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

@Component
public class DiscordConnector implements SystemConnector {

    private final ConnectorProperties properties;
    private final RestClient.Builder restClientBuilder;

    public DiscordConnector(ConnectorProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClientBuilder = restClientBuilder;
    }

    @Override
    public PolicyApp system() {
        return PolicyApp.DISCORD;
    }

    @Override
    public List<String> supportedCapabilities() {
        return List.of("ASSIGN_ROLE", "REMOVE_ROLE", "KICK");
    }

    @Override
    public boolean isConfigured() {
        return properties.getDiscordBotToken() != null && !properties.getDiscordBotToken().isBlank()
                && properties.getDiscordGuildId() != null && !properties.getDiscordGuildId().isBlank();
    }

    @Override
    public ConnectorTestResult testConnection(IntegrationConfig config) {
        if (!isConfigured()) {
            return new ConnectorTestResult(
                    IntegrationHealthStatus.UNCONFIGURED,
                    "DISCORD_BOT_TOKEN and DISCORD_GUILD_ID environment variables are required"
            );
        }
        try {
            RestClient client = clientFor(config);
            client.get()
                    .uri("/guilds/{guildId}", properties.getDiscordGuildId())
                    .header(HttpHeaders.AUTHORIZATION, "Bot " + properties.getDiscordBotToken())
                    .retrieve()
                    .toBodilessEntity();
            return new ConnectorTestResult(IntegrationHealthStatus.HEALTHY, "Discord guild verified");
        } catch (Exception ex) {
            return ConnectorHttpHelper.mapTestError("Discord", ex);
        }
    }

    @Override
    public ConnectorOutcome execute(ProvisioningTask task, Employee employee, IntegrationConfig config) {
        if (!isConfigured()) {
            return ConnectorOutcome.permanentError("UNCONFIGURED", "Discord credentials are not configured");
        }
        if (employee.getDiscordId() == null || employee.getDiscordId().isBlank()) {
            return ConnectorOutcome.permanentError("MISSING_DISCORD_ID", "Employee has no discordId");
        }
        RestClient client = clientFor(config);
        String userId = employee.getDiscordId().trim();
        String roleId = task.getEntitlementKey();

        try {
            if (task.getOperation() == PolicyActionType.ASSIGN_ROLE) {
                client.put()
                        .uri("/guilds/{guild}/members/{user}/roles/{role}",
                                properties.getDiscordGuildId(), userId, roleId)
                        .header(HttpHeaders.AUTHORIZATION, "Bot " + properties.getDiscordBotToken())
                        .retrieve()
                        .toBodilessEntity();
                return ConnectorOutcome.ok(userId);
            }
            if (task.getOperation() == PolicyActionType.REMOVE_ROLE) {
                client.delete()
                        .uri("/guilds/{guild}/members/{user}/roles/{role}",
                                properties.getDiscordGuildId(), userId, roleId)
                        .header(HttpHeaders.AUTHORIZATION, "Bot " + properties.getDiscordBotToken())
                        .retrieve()
                        .toBodilessEntity();
                return ConnectorOutcome.ok(userId);
            }
            if (task.getOperation() == PolicyActionType.KICK) {
                client.delete()
                        .uri("/guilds/{guild}/members/{user}",
                                properties.getDiscordGuildId(), userId)
                        .header(HttpHeaders.AUTHORIZATION, "Bot " + properties.getDiscordBotToken())
                        .retrieve()
                        .toBodilessEntity();
                return ConnectorOutcome.ok(userId);
            }
            return ConnectorOutcome.permanentError("UNSUPPORTED_OP", "Unsupported Discord operation: " + task.getOperation());
        } catch (RestClientResponseException ex) {
            return ConnectorHttpHelper.mapHttpError("Discord", ex);
        } catch (Exception ex) {
            return ConnectorOutcome.transientError("NETWORK_ERROR", "Discord request failed: " + ex.getClass().getSimpleName());
        }
    }

    private RestClient clientFor(IntegrationConfig config) {
        String base = (config != null && config.getBaseUrl() != null && !config.getBaseUrl().isBlank())
                ? config.getBaseUrl().trim()
                : properties.getDiscordApiBase();
        return restClientBuilder.clone().baseUrl(base).build();
    }
}
