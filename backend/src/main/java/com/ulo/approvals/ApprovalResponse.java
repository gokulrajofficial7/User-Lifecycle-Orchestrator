package com.ulo.approvals;

import com.ulo.grants.AccessGrantStatus;
import com.ulo.grants.RevocationOperationStatus;
import com.ulo.policies.PolicyApp;
import com.ulo.policies.PolicySimulationResponse;
import com.ulo.policies.PolicyTrigger;

import java.time.Instant;
import java.util.List;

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
        Instant createdAt,
        Long targetGrantId,
        String provisioningStatus,
        List<LinkedGrantSummary> linkedGrants,
        List<String> availableActions
) {
    public ApprovalResponse(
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
        this(
                id,
                employeeId,
                employeeName,
                employeeEmail,
                lifecycleAction,
                status,
                planVersion,
                plan,
                requestedByName,
                approverName,
                decisionReason,
                expiresAt,
                decidedAt,
                createdAt,
                null,
                "NONE",
                List.of(),
                List.of()
        );
    }

    public record LinkedGrantSummary(
            Long id,
            PolicyApp targetSystem,
            String entitlementKey,
            AccessGrantStatus status,
            RevocationOperationStatus revocationStatus,
            Long revocationTaskId,
            String revocationReason
    ) {
    }
}
