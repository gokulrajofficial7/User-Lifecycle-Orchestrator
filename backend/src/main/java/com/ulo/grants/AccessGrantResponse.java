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
        Instant revokedAt
) {
    public static AccessGrantResponse from(AccessGrant grant) {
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
                grant.getRevokedAt()
        );
    }
}
