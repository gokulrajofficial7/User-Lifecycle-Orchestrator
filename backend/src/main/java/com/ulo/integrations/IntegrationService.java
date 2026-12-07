package com.ulo.integrations;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.audit.AuditService;
import com.ulo.auth.UserPrincipal;
import com.ulo.common.exception.BadRequestException;
import com.ulo.common.security.UrlSafetyValidator;
import com.ulo.connectors.ConnectorRouter;
import com.ulo.connectors.ConnectorTestResult;
import com.ulo.connectors.SystemConnector;
import com.ulo.policies.PolicyApp;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class IntegrationService {

    private static final Set<String> FORBIDDEN_SECRET_KEYS = Set.of(
            "token", "secret", "password", "apikey", "api_key", "authorization", "credential", "privatekey"
    );

    private final IntegrationConfigRepository repository;
    private final ConnectorRouter connectorRouter;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public IntegrationService(IntegrationConfigRepository repository,
                              ConnectorRouter connectorRouter,
                              AuditService auditService,
                              ObjectMapper objectMapper) {
        this.repository = repository;
        this.connectorRouter = connectorRouter;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<IntegrationConfigResponse> listIntegrations() {
        return Arrays.stream(PolicyApp.values())
                .map(system -> {
                    IntegrationConfig cfg = repository.findBySystemName(system).orElse(null);
                    return toResponse(system, cfg);
                })
                .toList();
    }

    @Transactional
    public IntegrationConfigResponse updateIntegration(
            PolicyApp system,
            IntegrationConfigRequest request,
            UserPrincipal principal
    ) {
        if (request.nonSecretSettings() != null) {
            for (String key : request.nonSecretSettings().keySet()) {
                String normalized = key.toLowerCase(Locale.ROOT).replace("-", "");
                if (FORBIDDEN_SECRET_KEYS.stream().anyMatch(normalized::contains)) {
                    throw new BadRequestException("Secrets must be configured via environment variables, not integration settings");
                }
            }
        }

        IntegrationConfig cfg = repository.findBySystemName(system).orElseGet(() -> {
            IntegrationConfig fresh = new IntegrationConfig();
            fresh.setSystemName(system);
            fresh.setHealthStatus(IntegrationHealthStatus.UNKNOWN);
            return fresh;
        });

        cfg.setEnabled(request.enabled());
        cfg.setBaseUrl(UrlSafetyValidator.validateExternalBaseUrl(request.baseUrl()));
        if (request.nonSecretSettings() != null) {
            try {
                cfg.setConfigJson(objectMapper.writeValueAsString(request.nonSecretSettings()));
            } catch (JsonProcessingException ex) {
                throw new BadRequestException("Invalid settings JSON");
            }
        }

        IntegrationConfig saved = repository.save(cfg);
        auditService.record(
                principal.email(),
                "INTEGRATION_CONFIG_UPDATED",
                "INTEGRATION_CONFIG",
                system.name(),
                Map.of("system", system.name(), "enabled", saved.isEnabled())
        );
        return toResponse(system, saved);
    }

    @Transactional
    public IntegrationConfigResponse testIntegration(PolicyApp system, UserPrincipal principal) {
        IntegrationConfig cfg = repository.findBySystemName(system).orElseGet(() -> {
            IntegrationConfig fresh = new IntegrationConfig();
            fresh.setSystemName(system);
            fresh.setEnabled(false);
            return fresh;
        });

        SystemConnector connector = connectorRouter.getConnector(system);
        ConnectorTestResult result = connector != null
                ? connector.testConnection(cfg)
                : new ConnectorTestResult(IntegrationHealthStatus.ERROR, "Connector not registered");

        cfg.setLastHealthCheckAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        cfg.setHealthStatus(result.status());
        cfg.setLastError(result.status() == IntegrationHealthStatus.HEALTHY ? null : result.message());

        IntegrationConfig saved = repository.save(cfg);
        auditService.record(
                principal.email(),
                "INTEGRATION_TESTED",
                "INTEGRATION_CONFIG",
                system.name(),
                Map.of("system", system.name(), "healthStatus", result.status().name())
        );
        return toResponse(system, saved);
    }

    private IntegrationConfigResponse toResponse(PolicyApp system, IntegrationConfig cfg) {
        SystemConnector connector = connectorRouter.getConnector(system);
        boolean configuredViaEnv = connector != null && connector.isConfigured();
        String executionMode = configuredViaEnv
                ? "REAL"
                : (connectorRouter.isSimulatedMode() ? "SIMULATED" : "UNCONFIGURED");
        List<String> capabilities = connector != null ? connector.supportedCapabilities() : List.of();
        if (cfg == null) {
            return new IntegrationConfigResponse(
                    system,
                    false,
                    null,
                    configuredViaEnv,
                    executionMode,
                    configuredViaEnv ? IntegrationHealthStatus.UNKNOWN : IntegrationHealthStatus.UNCONFIGURED,
                    null,
                    null,
                    capabilities
            );
        }
        return new IntegrationConfigResponse(
                system,
                cfg.isEnabled(),
                cfg.getBaseUrl(),
                configuredViaEnv,
                executionMode,
                cfg.getHealthStatus(),
                cfg.getLastHealthCheckAt(),
                cfg.getLastError(),
                capabilities
        );
    }
}
