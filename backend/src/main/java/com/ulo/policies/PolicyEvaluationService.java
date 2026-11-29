package com.ulo.policies;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.policies.PolicySimulationResponse.MatchedPolicy;
import com.ulo.policies.PolicySimulationResponse.SimulatedAction;
import com.ulo.policies.PolicySimulationResponse.UnmatchedPolicy;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Pure, deterministic, dry-run policy evaluation service.
 * Never invokes external connectors or mutates provisioning/grant state.
 */
@Service
public class PolicyEvaluationService {

    private static final TypeReference<List<PolicyAction>> ACTION_LIST_TYPE = new TypeReference<>() {};

    private final ObjectMapper objectMapper;

    public PolicyEvaluationService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public PolicySimulationResponse evaluate(
            PolicyTrigger trigger,
            PolicySimulationRequest.Subject subject,
            List<Policy> policies
    ) {
        List<Policy> ordered = policies.stream()
                .sorted(Comparator.comparingInt(Policy::getPriority).thenComparing(Policy::getId, Comparator.nullsLast(Long::compareTo)))
                .toList();

        List<MatchedPolicy> matchedPolicies = new ArrayList<>();
        List<UnmatchedPolicy> unmatchedPolicies = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        Map<ActionKey, MutableActionAccumulator> deduplicatedActions = new LinkedHashMap<>();
        boolean requiresApproval = false;
        Integer defaultExpiryDays = null;

        for (Policy policy : ordered) {
            if (!policy.isEnabled()) {
                unmatchedPolicies.add(new UnmatchedPolicy(policy.getId(), policy.getName(), "Policy is disabled"));
                continue;
            }
            if (policy.getTrigger() != trigger) {
                unmatchedPolicies.add(new UnmatchedPolicy(
                        policy.getId(),
                        policy.getName(),
                        "Trigger mismatch: policy is configured for " + policy.getTrigger()
                ));
                continue;
            }

            PolicyConditions conditions = parseConditions(policy.getConditionsJson());
            EvaluationOutcome outcome = evaluateConditions(policy.getName(), conditions, subject, warnings);

            if (!outcome.matched()) {
                unmatchedPolicies.add(new UnmatchedPolicy(policy.getId(), policy.getName(), outcome.reason()));
                continue;
            }

            matchedPolicies.add(new MatchedPolicy(policy.getId(), policy.getName(), policy.getPriority()));
            if (policy.isRequiresApproval()) {
                requiresApproval = true;
            }
            if (policy.getDefaultExpiryDays() != null) {
                defaultExpiryDays = defaultExpiryDays == null
                        ? policy.getDefaultExpiryDays()
                        : Math.min(defaultExpiryDays, policy.getDefaultExpiryDays());
            }

            List<PolicyAction> actions = parseActions(policy.getActionsJson());
            for (PolicyAction action : actions) {
                Map<String, String> normalizedParams = normalizeParams(action.params());
                ActionKey key = new ActionKey(action.app(), action.type(), normalizedParams);
                MutableActionAccumulator acc = deduplicatedActions.computeIfAbsent(
                        key,
                        k -> new MutableActionAccumulator(action.app(), action.type(), normalizedParams)
                );
                if (!acc.sourcePolicyIds.contains(policy.getId())) {
                    acc.sourcePolicyIds.add(policy.getId());
                }
            }
        }

        List<SimulatedAction> finalActions = deduplicatedActions.values().stream()
                .map(acc -> new SimulatedAction(acc.app, acc.type, acc.params, List.copyOf(acc.sourcePolicyIds)))
                .toList();

        return new PolicySimulationResponse(
                matchedPolicies,
                unmatchedPolicies,
                finalActions,
                requiresApproval,
                defaultExpiryDays,
                warnings
        );
    }

    private EvaluationOutcome evaluateConditions(
            String policyName,
            PolicyConditions conditions,
            PolicySimulationRequest.Subject subject,
            List<String> warnings
    ) {
        if (conditions == null || conditions.isEmpty()) {
            warnings.add("Policy '" + policyName + "' has empty conditions and matches all subjects for its trigger");
            return EvaluationOutcome.match();
        }

        if (conditions.all() != null && !conditions.all().isEmpty()) {
            for (PolicyCondition condition : conditions.all()) {
                String actual = extractFieldValue(subject, condition.field());
                if (!matchesCondition(actual, condition)) {
                    return EvaluationOutcome.noMatch(formatConditionFailure("ALL", condition, actual));
                }
            }
        }

        if (conditions.any() != null && !conditions.any().isEmpty()) {
            boolean anyMatched = false;
            List<String> failedDetails = new ArrayList<>();
            for (PolicyCondition condition : conditions.any()) {
                String actual = extractFieldValue(subject, condition.field());
                if (matchesCondition(actual, condition)) {
                    anyMatched = true;
                    break;
                }
                failedDetails.add(condition.field().getJsonName() + " " + condition.op() + " " + condition.value()
                        + " (actual: " + (actual != null ? "'" + actual + "'" : "null") + ")");
            }
            if (!anyMatched) {
                return EvaluationOutcome.noMatch("ANY group failed: none matched [" + String.join("; ", failedDetails) + "]");
            }
        }

        return EvaluationOutcome.match();
    }

    private String formatConditionFailure(String group, PolicyCondition condition, String actual) {
        return group + " condition failed: " + condition.field().getJsonName() + " "
                + condition.op() + " " + condition.value()
                + " (actual: " + (actual != null ? "'" + actual + "'" : "null") + ")";
    }

    private String extractFieldValue(PolicySimulationRequest.Subject subject, PolicyField field) {
        if (subject == null) {
            return null;
        }
        return switch (field) {
            case DEPARTMENT -> subject.department();
            case ROLE -> subject.role();
            case EMPLOYMENT_TYPE -> subject.employmentType() != null ? subject.employmentType().name() : null;
            case LOCATION -> subject.location();
        };
    }

    private boolean matchesCondition(String actual, PolicyCondition condition) {
        JsonNode expectedNode = condition.value();
        return switch (condition.op()) {
            case EQ -> actual != null && actual.equalsIgnoreCase(expectedNode.asText().trim());
            case NEQ -> actual == null || !actual.equalsIgnoreCase(expectedNode.asText().trim());
            case CONTAINS -> actual != null
                    && actual.toLowerCase(Locale.ROOT).contains(expectedNode.asText().trim().toLowerCase(Locale.ROOT));
            case IN -> {
                if (actual == null || !expectedNode.isArray()) {
                    yield false;
                }
                for (JsonNode item : expectedNode) {
                    if (actual.equalsIgnoreCase(item.asText().trim())) {
                        yield true;
                    }
                }
                yield false;
            }
        };
    }

    private Map<String, String> normalizeParams(Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return Map.of();
        }
        return new TreeMap<>(params);
    }

    private PolicyConditions parseConditions(String json) {
        if (json == null || json.isBlank()) {
            return new PolicyConditions(List.of(), List.of());
        }
        try {
            return objectMapper.readValue(json, PolicyConditions.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Corrupted policy conditions JSON in database", ex);
        }
    }

    private List<PolicyAction> parseActions(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, ACTION_LIST_TYPE);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Corrupted policy actions JSON in database", ex);
        }
    }

    private record EvaluationOutcome(boolean matched, String reason) {
        static EvaluationOutcome match() {
            return new EvaluationOutcome(true, null);
        }

        static EvaluationOutcome noMatch(String reason) {
            return new EvaluationOutcome(false, reason);
        }
    }

    private record ActionKey(PolicyApp app, PolicyActionType type, Map<String, String> params) {
    }

    private static final class MutableActionAccumulator {
        final PolicyApp app;
        final PolicyActionType type;
        final Map<String, String> params;
        final List<Long> sourcePolicyIds = new ArrayList<>();

        MutableActionAccumulator(PolicyApp app, PolicyActionType type, Map<String, String> params) {
            this.app = app;
            this.type = type;
            this.params = params;
        }
    }
}
