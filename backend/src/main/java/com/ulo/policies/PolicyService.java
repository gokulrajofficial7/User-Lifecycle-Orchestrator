package com.ulo.policies;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.audit.AuditService;
import com.ulo.auth.UserPrincipal;
import com.ulo.common.exception.BadRequestException;
import com.ulo.common.exception.ConflictException;
import com.ulo.common.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class PolicyService {

    private static final TypeReference<List<PolicyAction>> ACTION_LIST_TYPE = new TypeReference<>() {};

    private final PolicyRepository policyRepository;
    private final PolicyValidator policyValidator;
    private final PolicyEvaluationService policyEvaluationService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public PolicyService(PolicyRepository policyRepository,
                         PolicyValidator policyValidator,
                         PolicyEvaluationService policyEvaluationService,
                         AuditService auditService,
                         ObjectMapper objectMapper) {
        this.policyRepository = policyRepository;
        this.policyValidator = policyValidator;
        this.policyEvaluationService = policyEvaluationService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<PolicyResponse> listPolicies() {
        return policyRepository.findAllByOrderByPriorityAscIdAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PolicyResponse getPolicy(Long id) {
        Policy policy = policyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Policy not found"));
        return toResponse(policy);
    }

    @Transactional
    public PolicyResponse createPolicy(PolicyRequest request, UserPrincipal principal) {
        String trimmedName = request.name().trim();
        if (policyRepository.existsByNameIgnoreCase(trimmedName)) {
            throw new ConflictException("A policy with this name already exists");
        }
        policyValidator.validate(request);

        Policy policy = new Policy();
        applyRequest(policy, request, trimmedName);
        if (request.enabled() != null) {
            policy.setEnabled(request.enabled());
        } else {
            policy.setEnabled(true);
        }

        Policy saved = policyRepository.saveAndFlush(policy);
        auditService.record(
                principal.email(),
                "POLICY_CREATED",
                "POLICY",
                String.valueOf(saved.getId()),
                buildAuditPayload(saved)
        );
        return toResponse(saved);
    }

    @Transactional
    public PolicyResponse updatePolicy(Long id, PolicyRequest request, UserPrincipal principal) {
        Policy policy = policyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Policy not found"));

        if (request.version() != null && !request.version().equals(policy.getVersion())) {
            throw new ConflictException(
                    "Policy version conflict: current version is " + policy.getVersion() + ", received " + request.version()
            );
        }

        String trimmedName = request.name().trim();
        if (policyRepository.existsByNameIgnoreCaseAndIdNot(trimmedName, id)) {
            throw new ConflictException("A policy with this name already exists");
        }
        policyValidator.validate(request);

        applyRequest(policy, request, trimmedName);
        if (request.enabled() != null) {
            policy.setEnabled(request.enabled());
        }

        Policy saved = policyRepository.saveAndFlush(policy);
        auditService.record(
                principal.email(),
                "POLICY_UPDATED",
                "POLICY",
                String.valueOf(saved.getId()),
                buildAuditPayload(saved)
        );
        return toResponse(saved);
    }

    @Transactional
    public PolicyResponse togglePolicy(Long id, UserPrincipal principal) {
        Policy policy = policyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Policy not found"));

        policy.setEnabled(!policy.isEnabled());
        Policy saved = policyRepository.saveAndFlush(policy);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("policyId", saved.getId());
        payload.put("name", saved.getName());
        payload.put("enabled", saved.isEnabled());
        payload.put("version", saved.getVersion());

        auditService.record(
                principal.email(),
                "POLICY_TOGGLED",
                "POLICY",
                String.valueOf(saved.getId()),
                payload
        );
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PolicySimulationResponse simulate(PolicySimulationRequest request) {
        List<Policy> policies = policyRepository.findAllByOrderByPriorityAscIdAsc();
        return policyEvaluationService.evaluate(request.trigger(), request.employee(), policies);
    }

    private void applyRequest(Policy policy, PolicyRequest request, String trimmedName) {
        policy.setName(trimmedName);
        policy.setTrigger(request.trigger());

        PolicyConditions conditions = request.conditions() != null
                ? request.conditions()
                : new PolicyConditions(List.of(), List.of());

        policy.setConditionsJson(serializeJson(conditions));
        policy.setActionsJson(serializeJson(request.actions()));

        PolicyAction primaryAction = request.actions().get(0);
        policy.setTargetSystem(primaryAction.app().name());
        policy.setEntitlementKey(primaryAction.type().name());

        policy.setRequiresApproval(request.requiresApproval() != null ? request.requiresApproval() : true);
        policy.setApprover(request.approver() != null && !request.approver().isBlank()
                ? request.approver().trim()
                : "MANAGER");
        policy.setDefaultExpiryDays(request.defaultExpiryDays());
        policy.setPriority(request.priority());
    }

    private PolicyResponse toResponse(Policy policy) {
        PolicyConditions conditions = deserializeConditions(policy.getConditionsJson());
        List<PolicyAction> actions = deserializeActions(policy.getActionsJson());
        return new PolicyResponse(
                policy.getId(),
                policy.getName(),
                policy.getTrigger(),
                conditions,
                actions,
                policy.isRequiresApproval(),
                policy.getApprover(),
                policy.getDefaultExpiryDays(),
                policy.getPriority(),
                policy.isEnabled(),
                policy.getVersion(),
                policy.getCreatedAt(),
                policy.getUpdatedAt()
        );
    }

    private String serializeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new BadRequestException("Invalid policy JSON structure");
        }
    }

    private PolicyConditions deserializeConditions(String json) {
        if (json == null || json.isBlank()) {
            return new PolicyConditions(List.of(), List.of());
        }
        try {
            return objectMapper.readValue(json, PolicyConditions.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Corrupted policy conditions JSON", ex);
        }
    }

    private List<PolicyAction> deserializeActions(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, ACTION_LIST_TYPE);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Corrupted policy actions JSON", ex);
        }
    }

    private Map<String, Object> buildAuditPayload(Policy policy) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("policyId", policy.getId());
        payload.put("name", policy.getName());
        payload.put("trigger", policy.getTrigger().name());
        payload.put("priority", policy.getPriority());
        payload.put("enabled", policy.isEnabled());
        payload.put("requiresApproval", policy.isRequiresApproval());
        payload.put("version", policy.getVersion());
        return payload;
    }
}
