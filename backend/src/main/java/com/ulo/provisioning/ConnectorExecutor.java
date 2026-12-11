package com.ulo.provisioning;

import com.ulo.employees.Employee;

public interface ConnectorExecutor {
    ConnectorOutcome execute(ProvisioningTask task, Employee employee);

    default boolean verify(ProvisioningTask task, Employee employee) {
        return false;
    }
}
