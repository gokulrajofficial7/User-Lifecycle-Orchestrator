package com.ulo.residue;

import com.ulo.policies.PolicyApp;

import java.time.Instant;

public record ResidueFindingResponse(
        Long id,
        Long employeeId,
        String employeeName,
        String employeeStatus,
        PolicyApp targetSystem,
        String externalAccountId,
        String entitlementKey,
        String severity,
        String status,
        Instant detectedAt,
        Instant resolvedAt
) {
    public static ResidueFindingResponse from(ResidueFinding f) {
        return new ResidueFindingResponse(
                f.getId(),
                f.getEmployee() != null ? f.getEmployee().getId() : null,
                f.getEmployee() != null ? f.getEmployee().getName() : null,
                f.getEmployee() != null ? f.getEmployee().getStatus().name() : null,
                f.getTargetSystem(),
                f.getExternalAccountId(),
                f.getEntitlementKey(),
                f.getSeverity(),
                f.getStatus(),
                f.getDetectedAt(),
                f.getResolvedAt()
        );
    }
}
