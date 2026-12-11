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
            if (c.system() != null) {
                connectors.put(c.system(), c);
            }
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
        if (isRevokeOperation(task.getOperation())) {
            if (outcome.success()) {
                boolean absent = connector.verifyEntitlementAbsent(task, employee, config);
                if (!absent) {
                    return ConnectorOutcome.transientError(
                            "REMOTE_ABSENCE_NOT_VERIFIED",
                            "Remote entitlement could not be verified absent after revocation"
                    );
                }
                return ConnectorOutcome.revokedVerified(outcome.externalAccountId(), false);
            }
            if ("HTTP_404".equals(outcome.errorCode()) && connector.verifyEntitlementAbsent(task, employee, config)) {
                return ConnectorOutcome.revokedVerified(employee.getEmployeeCode(), false);
            }
        }
        return outcome;
    }

    @Override
    public boolean verify(ProvisioningTask task, Employee employee) {
        SystemConnector connector = connectors.get(task.getTargetSystem());
        if (connector == null || !connector.isConfigured()) {
            return false;
        }
        IntegrationConfig config = integrationConfigRepository.findBySystemName(task.getTargetSystem()).orElse(null);
        if (config != null && !config.isEnabled()) {
            return false;
        }
        if (isRevokeOperation(task.getOperation())) {
            return connector.verifyEntitlementAbsent(task, employee, config);
        }
        if (task.getOperation() == PolicyActionType.ADD_TO_TEAM || task.getOperation() == PolicyActionType.ASSIGN_ROLE) {
            return connector.verifyEntitlementPresent(task, employee, config);
        }
        return false;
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
