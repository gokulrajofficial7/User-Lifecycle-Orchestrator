package com.ulo.grants;

import com.ulo.approvals.ApprovalResponse;
import com.ulo.policies.PolicyApp;

public record DirectGrantResponse(
        Long employeeId,
        PolicyApp targetSystem,
        String entitlementKey,
        boolean approvalRequired,
        String status,
        Long approvalRequestId,
        Long provisioningTaskId,
        ApprovalResponse approvalRequest
) {
}
