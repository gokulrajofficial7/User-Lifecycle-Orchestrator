package com.ulo.provisioning;

import com.ulo.employees.Employee;

public interface GrantReconciliationHook {
    void onTaskSucceeded(ProvisioningTask task, Employee employee, ConnectorOutcome outcome);

    default void onTaskRunning(ProvisioningTask task, Employee employee) {}

    default void onTaskFailed(ProvisioningTask task, Employee employee, boolean dead) {}
}
