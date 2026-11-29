package com.ulo.approvals;

import com.ulo.employees.Employee;
import com.ulo.policies.PolicySimulationResponse;

/**
 * Hook invoked when a lifecycle plan is approved or requires no approval.
 * Implemented by the provisioning engine in Day 3 Module 2.
 */
public interface ProvisioningPlanDispatcher {
    int dispatchPlan(Employee employee, PolicySimulationResponse plan, Long approvalRequestId, String actor);
}
