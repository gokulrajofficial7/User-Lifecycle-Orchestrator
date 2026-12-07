package com.ulo.workflows;

import com.ulo.approvals.ApprovalStatus;
import com.ulo.employees.EmployeeStatus;
import com.ulo.policies.PolicyTrigger;

import java.time.Instant;

public record WorkflowSummaryResponse(
        Long id,
        Long employeeId,
        String employeeCode,
        String employeeName,
        String department,
        PolicyTrigger lifecycleAction,
        EmployeeStatus employeeStatus,
        ApprovalStatus approvalStatus,
        Long planVersion,
        int totalTasks,
        int doneTasks,
        int pendingTasks,
        int failedTasks,
        Instant createdAt,
        Instant decidedAt
) {
}
