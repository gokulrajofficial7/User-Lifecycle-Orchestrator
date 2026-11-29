package com.ulo.policies;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.common.exception.BadRequestException;
import com.ulo.employees.EmploymentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PolicyEvaluationServiceTest {

    private ObjectMapper objectMapper;
    private PolicyValidator validator;
    private PolicyEvaluationService evaluationService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        validator = new PolicyValidator();
        evaluationService = new PolicyEvaluationService(objectMapper);
    }

    private Policy buildPolicy(
            Long id,
            String name,
            PolicyTrigger trigger,
            int priority,
            boolean enabled,
            boolean requiresApproval,
            Integer defaultExpiryDays,
            PolicyConditions conditions,
            List<PolicyAction> actions
    ) throws Exception {
        Policy p = new Policy();
        p.setId(id);
        p.setName(name);
        p.setTrigger(trigger);
        p.setPriority(priority);
        p.setEnabled(enabled);
        p.setRequiresApproval(requiresApproval);
        p.setDefaultExpiryDays(defaultExpiryDays);
        p.setConditionsJson(objectMapper.writeValueAsString(conditions));
        p.setActionsJson(objectMapper.writeValueAsString(actions));
        p.setTargetSystem(actions.get(0).app().name());
        p.setEntitlementKey(actions.get(0).type().name());
        return p;
    }

    @Test
    void evaluatesAllOperatorsAllAndAnyPriorityDeduplicationAndExplainability() throws Exception {
        Policy p1 = buildPolicy(
                1L, "Engineering Base", PolicyTrigger.JOINER, 1, true, false, 90,
                new PolicyConditions(
                        List.of(
                                new PolicyCondition(PolicyField.DEPARTMENT, PolicyOperator.EQ, objectMapper.readTree("\"Engineering\"")),
                                new PolicyCondition(PolicyField.EMPLOYMENT_TYPE, PolicyOperator.IN, objectMapper.readTree("[\"FULL_TIME\",\"INTERN\"]"))
                        ),
                        List.of(
                                new PolicyCondition(PolicyField.ROLE, PolicyOperator.CONTAINS, objectMapper.readTree("\"Engineer\"")),
                                new PolicyCondition(PolicyField.LOCATION, PolicyOperator.EQ, objectMapper.readTree("\"NYC\""))
                        )
                ),
                List.of(new PolicyAction(PolicyApp.GITHUB, PolicyActionType.ADD_TO_TEAM, Map.of("teamSlug", "eng-core")))
        );

        Policy p2 = buildPolicy(
                2L, "Non-Contractor GitHub", PolicyTrigger.JOINER, 2, true, true, 30,
                new PolicyConditions(
                        List.of(new PolicyCondition(PolicyField.EMPLOYMENT_TYPE, PolicyOperator.NEQ, objectMapper.readTree("\"CONTRACTOR\""))),
                        List.of()
                ),
                List.of(
                        new PolicyAction(PolicyApp.GITHUB, PolicyActionType.ADD_TO_TEAM, Map.of("teamSlug", "eng-core")),
                        new PolicyAction(PolicyApp.SLACK, PolicyActionType.NOTIFY, Map.of("channel", "#eng-onboarding"))
                )
        );

        Policy pDisabled = buildPolicy(
                3L, "Disabled Policy", PolicyTrigger.JOINER, 0, false, false, null,
                new PolicyConditions(List.of(), List.of()),
                List.of(new PolicyAction(PolicyApp.DISCORD, PolicyActionType.ASSIGN_ROLE, Map.of("roleId", "r1")))
        );

        Policy pUnmatched = buildPolicy(
                4L, "Finance Only", PolicyTrigger.JOINER, 5, true, false, null,
                new PolicyConditions(
                        List.of(new PolicyCondition(PolicyField.DEPARTMENT, PolicyOperator.EQ, objectMapper.readTree("\"Finance\""))),
                        List.of()
                ),
                List.of(new PolicyAction(PolicyApp.EMAIL, PolicyActionType.SEND_EMAIL, Map.of("template", "fin")))
        );

        PolicySimulationRequest.Subject subject = new PolicySimulationRequest.Subject(
                "Engineering", "Senior Backend Engineer", EmploymentType.FULL_TIME, "Bangalore"
        );

        PolicySimulationResponse response = evaluationService.evaluate(
                PolicyTrigger.JOINER, subject, List.of(p4OrReorder(pUnmatched), p2, pDisabled, p1)
        );

        assertThat(response.matchedPolicies()).extracting(PolicySimulationResponse.MatchedPolicy::id)
                .containsExactly(1L, 2L);
        assertThat(response.unmatchedPolicies()).hasSize(2);
        assertThat(response.unmatchedPolicies())
                .anySatisfy(u -> {
                    assertThat(u.id()).isEqualTo(3L);
                    assertThat(u.reason()).contains("disabled");
                })
                .anySatisfy(u -> {
                    assertThat(u.id()).isEqualTo(4L);
                    assertThat(u.reason()).contains("department EQ");
                });

        assertThat(response.actions()).hasSize(2);
        assertThat(response.actions().get(0).app()).isEqualTo(PolicyApp.GITHUB);
        assertThat(response.actions().get(0).sourcePolicyIds()).containsExactly(1L, 2L);
        assertThat(response.actions().get(1).app()).isEqualTo(PolicyApp.SLACK);
        assertThat(response.requiresApproval()).isTrue();
        assertThat(response.defaultExpiryDays()).isEqualTo(30);
    }

    private Policy p4OrReorder(Policy p) {
        return p;
    }

    @Test
    void emptyConditionsMatchUnconditionallyWithWarning() throws Exception {
        Policy p = buildPolicy(
                10L, "Default Welcome", PolicyTrigger.JOINER, 10, true, false, null,
                new PolicyConditions(List.of(), List.of()),
                List.of(new PolicyAction(PolicyApp.EMAIL, PolicyActionType.SEND_EMAIL, Map.of("template", "welcome")))
        );

        PolicySimulationResponse res = evaluationService.evaluate(
                PolicyTrigger.JOINER,
                new PolicySimulationRequest.Subject("HR", "Specialist", EmploymentType.FULL_TIME, "London"),
                List.of(p)
        );

        assertThat(res.matchedPolicies()).hasSize(1);
        assertThat(res.warnings()).anyMatch(w -> w.contains("empty conditions"));
    }

    @Test
    void validatorRejectsIncompatibleOperatorValuesAndUnsupportedFields() throws Exception {
        PolicyRequest badIn = new PolicyRequest(
                "Bad IN",
                PolicyTrigger.JOINER,
                new PolicyConditions(
                        List.of(new PolicyCondition(PolicyField.DEPARTMENT, PolicyOperator.IN, objectMapper.readTree("\"Engineering\""))),
                        List.of()
                ),
                List.of(new PolicyAction(PolicyApp.GITHUB, PolicyActionType.ADD_TO_TEAM, Map.of("teamSlug", "eng"))),
                true, "MANAGER", 90, 1, true, null
        );
        assertThatThrownBy(() -> validator.validate(badIn)).isInstanceOf(BadRequestException.class);

        PolicyRequest badEmpType = new PolicyRequest(
                "Bad EmpType",
                PolicyTrigger.JOINER,
                new PolicyConditions(
                        List.of(new PolicyCondition(PolicyField.EMPLOYMENT_TYPE, PolicyOperator.EQ, objectMapper.readTree("\"FREELANCER\""))),
                        List.of()
                ),
                List.of(new PolicyAction(PolicyApp.GITHUB, PolicyActionType.ADD_TO_TEAM, Map.of("teamSlug", "eng"))),
                true, "MANAGER", 90, 1, true, null
        );
        assertThatThrownBy(() -> validator.validate(badEmpType)).isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> PolicyField.fromJson("salary")).isInstanceOf(IllegalArgumentException.class);
    }
}
