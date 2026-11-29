package com.ulo.approvals;

import com.ulo.employees.EmployeeStatus;

public record LifecycleTriggerResponse(
        Long employeeId,
        EmployeeStatus status,
        Long planVersion,
        Long approvalRequestId,
        int tasksCreated,
        boolean requiresApproval
) {
}
