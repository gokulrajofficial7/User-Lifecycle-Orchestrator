package com.ulo.connectors;

import com.ulo.employees.Employee;
import com.ulo.integrations.IntegrationConfig;
import com.ulo.integrations.IntegrationConfigRepository;
import com.ulo.policies.PolicyApp;
import com.ulo.provisioning.ConnectorExecutor;
import com.ulo.provisioning.ConnectorOutcome;
import com.ulo.provisioning.ProvisioningTask;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class ConnectorRouter implements ConnectorExecutor {

    private final Map<PolicyApp, SystemConnector> connectors = new EnumMap<>(PolicyApp.class);
    private final IntegrationConfigRepository integrationConfigRepository;

    public ConnectorRouter(List<SystemConnector> connectorList,
                           IntegrationConfigRepository integrationConfigRepository) {
        for (SystemConnector c : connectorList) {
            connectors.put(c.system(), c);
        }
        this.integrationConfigRepository = integrationConfigRepository;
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
        return connector.execute(task, employee, config);
    }

    public SystemConnector getConnector(PolicyApp system) {
        return connectors.get(system);
    }
}
