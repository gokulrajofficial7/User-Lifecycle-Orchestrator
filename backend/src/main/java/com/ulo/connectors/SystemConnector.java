package com.ulo.connectors;

import com.ulo.employees.Employee;
import com.ulo.integrations.IntegrationConfig;
import com.ulo.policies.PolicyApp;
import com.ulo.provisioning.ConnectorOutcome;
import com.ulo.provisioning.ProvisioningTask;

import java.util.List;

public interface SystemConnector {
    PolicyApp system();

    List<String> supportedCapabilities();

    boolean isConfigured();

    ConnectorTestResult testConnection(IntegrationConfig config);

    ConnectorOutcome execute(ProvisioningTask task, Employee employee, IntegrationConfig config);

    default boolean verifyEntitlementAbsent(ProvisioningTask task, Employee employee, IntegrationConfig config) {
        return true;
    }

    default boolean verifyEntitlementPresent(ProvisioningTask task, Employee employee, IntegrationConfig config) {
        return false;
    }
}
