package com.ulo.approvals;

import com.ulo.policies.PolicyTrigger;
import jakarta.validation.constraints.NotNull;

public record LifecycleTriggerRequest(
        @NotNull(message = "Lifecycle trigger is required")
        PolicyTrigger trigger
) {
}
