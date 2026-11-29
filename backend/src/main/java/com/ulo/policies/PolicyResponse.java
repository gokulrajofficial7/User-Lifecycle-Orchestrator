package com.ulo.policies;

import java.time.Instant;
import java.util.List;

public record PolicyResponse(
        Long id,
        String name,
        PolicyTrigger trigger,
        PolicyConditions conditions,
        List<PolicyAction> actions,
        boolean requiresApproval,
        String approver,
        Integer defaultExpiryDays,
        int priority,
        boolean enabled,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
}
