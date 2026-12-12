package com.ulo.provisioning;

import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;

import java.time.Instant;

public record ProvisioningTaskResponse(
        Long id,
        Long employeeId,
        String employeeName,
        String employeeEmail,
        Long approvalRequestId,
        PolicyApp targetSystem,
        PolicyActionType operation,
        String entitlementKey,
        ProvisioningTaskStatus status,
        int attemptCount,
        int maxAttempts,
        String errorCode,
        String errorMessage,
        Long planVersion,
        String executionMode,
        Instant nextRetryAt,
        Instant executedAt,
        Instant createdAt
) {
    public static ProvisioningTaskResponse from(ProvisioningTask task) {
        return new ProvisioningTaskResponse(
                task.getId(),
                task.getEmployee().getId(),
                task.getEmployee().getName(),
                task.getEmployee().getEmail(),
                task.getApprovalRequest() != null ? task.getApprovalRequest().getId() : null,
                task.getTargetSystem(),
                task.getOperation(),
                task.getEntitlementKey(),
                task.getStatus(),
                task.getAttemptCount(),
                task.getMaxAttempts(),
                task.getErrorCode(),
                task.getErrorMessage(),
                task.getPlanVersion(),
                task.getExecutionMode(),
                task.getNextRetryAt(),
                task.getExecutedAt(),
                task.getCreatedAt()
        );
    }
}
