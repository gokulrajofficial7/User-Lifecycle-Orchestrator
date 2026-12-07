package com.ulo.grants;

import com.ulo.policies.PolicyApp;

public record CatalogResourceResponse(
        String id,
        PolicyApp targetSystem,
        String entitlementKey,
        String displayName,
        String policyName,
        boolean requiresApproval,
        boolean simulatedMode
) {
}
