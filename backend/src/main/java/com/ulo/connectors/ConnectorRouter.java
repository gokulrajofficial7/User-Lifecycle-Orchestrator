package com.ulo.connectors;

import com.ulo.employees.Employee;
import com.ulo.integrations.IntegrationConfig;
import com.ulo.integrations.IntegrationConfigRepository;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.provisioning.ConnectorExecutor;
import com.ulo.provisioning.ConnectorOutcome;
import com.ulo.provisioning.ProvisioningTask;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class ConnectorRouter implements ConnectorExecutor {

    private final Map<PolicyApp, SystemConnector> connectors = new EnumMap<>(PolicyApp.class);
    private final IntegrationConfigRepository integrationConfigRepository;
    private final ConnectorProperties connectorProperties;

    public ConnectorRouter(List<SystemConnector> connectorList,
                           IntegrationConfigRepository integrationConfigRepository,
                           ConnectorProperties connectorProperties) {
        for (SystemConnector c : connectorList) {
            connectors.put(c.system(), c);
        }
        this.integrationConfigRepository = integrationConfigRepository;
        this.connectorProperties = connectorProperties;
    }

    @Override
    public ConnectorOutcome execute(ProvisioningTask task, Employee employee) {
        SystemConnector connector = connectors.get(task.getTargetSystem());
        if (connector == null) {
            return ConnectorOutcome.permanentError("UNKNOWN_CONNECTOR", "No connector registered for " + task.getTargetSystem());
        }
        IntegrationConfig config = integrationConfigRepository.findBySystemName(task.getTargetSystem()).orElse(null);
        if (config != null && !config.isEnabled()) {
            return ConnectorOutcome.permanentError("INTEGRATION_DISABLED", task.getTargetSystem() + " integration is disabled");
        }
        if (!connector.isConfigured() && connectorProperties.isSimulatedMode()) {
            String simId = "DEMO-SIMULATED:"
                    + task.getTargetSystem().name().toLowerCase(Locale.ROOT)
                    + "-"
                    + employee.getEmployeeCode().toLowerCase(Locale.ROOT);
            if (isRevokeOperation(task.getOperation())) {
                return ConnectorOutcome.revokedVerified(simId, true);
            }
            return ConnectorOutcome.simulatedOk(simId);
        }
        ConnectorOutcome outcome = connector.execute(task, employee, config);
        if (outcome.success() && isRevokeOperation(task.getOperation())) {
            boolean absent = connector.verifyEntitlementAbsent(task, employee, config);
            if (!absent) {
                return ConnectorOutcome.transientError(
                        "REMOTE_ABSENCE_NOT_VERIFIED",
                        "Remote entitlement could not be verified absent after revocation"
                );
            }
            return ConnectorOutcome.revokedVerified(outcome.externalAccountId(), false);
        }
        return outcome;
    }

    private boolean isRevokeOperation(PolicyActionType op) {
        return op == PolicyActionType.REMOVE_FROM_TEAM
                || op == PolicyActionType.REMOVE_ROLE
                || op == PolicyActionType.KICK;
    }

    public boolean isSimulatedMode() {
        return connectorProperties.isSimulatedMode();
    }

    public SystemConnector getConnector(PolicyApp system) {
        return connectors.get(system);
    }
}
