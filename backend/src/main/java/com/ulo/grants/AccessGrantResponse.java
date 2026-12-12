package com.ulo.grants;

import com.ulo.policies.PolicyApp;

import java.time.Instant;

public record AccessGrantResponse(
        Long id,
        Long employeeId,
        String employeeName,
        String employeeEmail,
        PolicyApp targetSystem,
        String entitlementKey,
        String externalAccountId,
        AccessGrantStatus status,
        Instant grantedAt,
        Instant expiresAt,
        Instant revokedAt,
        RevocationOperationStatus revocationStatus,
        RevocationInitiatorType revocationInitiatorType,
        Long revocationRequestedByUserId,
        String revocationReason,
        Long revocationTaskId,
        Instant revocationRequestedAt,
        int revocationAttempt,
        String executionMode,
        String simulatedRoleStatus
) {
    public static AccessGrantResponse from(AccessGrant grant) {
        String mode = grant.getExecutionMode();
        if (mode == null && grant.getExternalAccountId() != null && grant.getExternalAccountId().startsWith("DEMO-SIMULATED:")) {
            mode = "SIMULATED";
        }
        String simRoleStatus = ("SIMULATED".equals(mode) && grant.getStatus() == AccessGrantStatus.ACTIVE)
                ? "SIMULATED_ASSIGNED"
                : null;
        return new AccessGrantResponse(
                grant.getId(),
                grant.getEmployee().getId(),
                grant.getEmployee().getName(),
                grant.getEmployee().getEmail(),
                grant.getTargetSystem(),
                grant.getEntitlementKey(),
                grant.getExternalAccountId(),
                grant.getStatus(),
                grant.getGrantedAt(),
                grant.getExpiresAt(),
                grant.getRevokedAt(),
                grant.getRevocationStatus(),
                grant.getRevocationInitiatorType(),
                grant.getRevocationRequestedByUserId(),
                grant.getRevocationReason(),
                grant.getRevocationTaskId(),
                grant.getRevocationRequestedAt(),
                grant.getRevocationAttempt(),
                mode,
                simRoleStatus
        );
    }
}
