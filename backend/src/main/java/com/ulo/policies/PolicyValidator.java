package com.ulo.policies;

import com.fasterxml.jackson.databind.JsonNode;
import com.ulo.common.exception.BadRequestException;
import com.ulo.employees.EmploymentType;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class PolicyValidator {

    public List<String> validate(PolicyRequest request) {
        List<String> warnings = new ArrayList<>();

        if (request.conditions() == null || request.conditions().isEmpty()) {
            if (request.trigger() == PolicyTrigger.JOINER || request.trigger() == PolicyTrigger.MOVER) {
                throw new BadRequestException(request.trigger() + " policies must define at least one condition");
            }
            warnings.add("Policy has empty conditions and will match all subjects for trigger " + request.trigger());
        } else {
            validateConditionList(request.conditions().all(), "all");
            validateConditionList(request.conditions().any(), "any");
        }

        if (request.actions() == null || request.actions().isEmpty()) {
            throw new BadRequestException("Policy must define at least one action");
        }

        for (int i = 0; i < request.actions().size(); i++) {
            PolicyAction action = request.actions().get(i);
            if (action.app() == null || action.type() == null) {
                throw new BadRequestException("Action at index " + i + " must specify both app and type");
            }
            if ((action.type() == PolicyActionType.REMOVE_FROM_TEAM
                    || action.type() == PolicyActionType.REMOVE_ROLE
                    || action.type() == PolicyActionType.KICK)
                    && request.trigger() != PolicyTrigger.LEAVER) {
                throw new BadRequestException(action.type() + " is allowed only in LEAVER policies");
            }
            if (action.params() != null) {
                for (var entry : action.params().entrySet()) {
                    if (entry.getKey() == null || entry.getKey().isBlank()) {
                        throw new BadRequestException("Action param key at index " + i + " must not be blank");
                    }
                }
            }
        }

        return warnings;
    }

    private void validateConditionList(List<PolicyCondition> conditions, String groupName) {
        if (conditions == null) {
            return;
        }
        for (int i = 0; i < conditions.size(); i++) {
            PolicyCondition cond = conditions.get(i);
            if (cond.field() == null) {
                throw new BadRequestException("Condition field is required in " + groupName + "[" + i + "]");
            }
            if (cond.op() == null) {
                throw new BadRequestException("Condition operator is required in " + groupName + "[" + i + "]");
            }
            JsonNode value = cond.value();
            if (value == null || value.isNull()) {
                throw new BadRequestException("Condition value is required in " + groupName + "[" + i + "]");
            }

            if (cond.op() == PolicyOperator.IN) {
                if (!value.isArray() || value.isEmpty()) {
                    throw new BadRequestException(
                            "Operator IN requires a non-empty string array in " + groupName + "[" + i + "]"
                    );
                }
                for (JsonNode element : value) {
                    if (!element.isTextual() || element.asText().isBlank()) {
                        throw new BadRequestException(
                                "Operator IN array elements must be non-blank strings in " + groupName + "[" + i + "]"
                        );
                    }
                    validateEmploymentTypeValueIfApplicable(cond.field(), cond.op(), element.asText(), groupName, i);
                }
            } else {
                if (!value.isTextual() || value.asText().isBlank()) {
                    throw new BadRequestException(
                            "Operator " + cond.op() + " requires a non-blank string value in " + groupName + "[" + i + "]"
                    );
                }
                validateEmploymentTypeValueIfApplicable(cond.field(), cond.op(), value.asText(), groupName, i);
            }
        }
    }

    private void validateEmploymentTypeValueIfApplicable(
            PolicyField field,
            PolicyOperator op,
            String rawValue,
            String groupName,
            int index
    ) {
        if (field != PolicyField.EMPLOYMENT_TYPE || op == PolicyOperator.CONTAINS) {
            return;
        }
        try {
            EmploymentType.valueOf(rawValue.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException(
                    "Invalid employmentType value '" + rawValue + "' in " + groupName + "[" + index + "]"
            );
        }
    }
}
