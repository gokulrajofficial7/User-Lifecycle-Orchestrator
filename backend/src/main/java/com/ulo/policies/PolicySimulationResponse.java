package com.ulo.policies;

import java.util.List;
import java.util.Map;

public record PolicySimulationResponse(
        List<MatchedPolicy> matchedPolicies,
        List<UnmatchedPolicy> unmatchedPolicies,
        List<SimulatedAction> actions,
        boolean requiresApproval,
        Integer defaultExpiryDays,
        List<String> warnings
) {
    public record MatchedPolicy(
            Long id,
            String name,
            int priority
    ) {
    }

    public record UnmatchedPolicy(
            Long id,
            String name,
            String reason
    ) {
    }

    public record SimulatedAction(
            PolicyApp app,
            PolicyActionType type,
            Map<String, String> params,
            List<Long> sourcePolicyIds
    ) {
    }
}
