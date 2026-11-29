package com.ulo.provisioning;

import com.ulo.employees.Employee;

public interface GrantReconciliationHook {
    void onTaskSucceeded(ProvisioningTask task, Employee employee, ConnectorOutcome outcome);
}
