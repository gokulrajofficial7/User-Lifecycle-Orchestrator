package com.ulo.approvals;

import com.ulo.policies.PolicySimulationResponse;
import com.ulo.policies.PolicyTrigger;

import java.time.Instant;

public record ApprovalResponse(
        Long id,
        Long employeeId,
        String employeeName,
        String employeeEmail,
        PolicyTrigger lifecycleAction,
        ApprovalStatus status,
        Long planVersion,
        PolicySimulationResponse plan,
        String requestedByName,
        String approverName,
        String decisionReason,
        Instant expiresAt,
        Instant decidedAt,
        Instant createdAt
) {
}
