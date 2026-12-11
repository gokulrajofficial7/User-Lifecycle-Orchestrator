package com.ulo.approvals;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.audit.AuditService;
import com.ulo.auth.AccessControlService;
import com.ulo.auth.RecoveryEmailService;
import com.ulo.auth.UserPrincipal;
import com.ulo.common.exception.BadRequestException;
import com.ulo.common.exception.ConflictException;
import com.ulo.common.exception.ForbiddenException;
import com.ulo.common.exception.ResourceNotFoundException;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmployeeStatusService;
import com.ulo.users.AccountSecurityStatus;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantService;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.grants.RevocationInitiatorType;
import com.ulo.grants.RevocationOperationStatus;
import com.ulo.notifications.NotificationService;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.policies.PolicyEvaluationService;
import com.ulo.policies.PolicyRepository;
import com.ulo.policies.PolicySimulationRequest;
import com.ulo.policies.PolicySimulationResponse;
import com.ulo.policies.PolicyTrigger;
import com.ulo.provisioning.ProvisioningTask;
import com.ulo.provisioning.ProvisioningTaskRepository;
import com.ulo.provisioning.ProvisioningTaskStatus;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class ApprovalService {

    private static final long APPROVAL_TTL_HOURS = 48L;

    private final ApprovalRequestRepository approvalRequestRepository;
    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final PolicyRepository policyRepository;
    private final PolicyEvaluationService policyEvaluationService;
    private final AccessControlService accessControlService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<ProvisioningPlanDispatcher> planDispatcherProvider;
    @Autowired(required = false)
    private NotificationService notificationService;
    @Autowired(required = false)
    private RecoveryEmailService recoveryEmailService;
    @Autowired(required = false)
    private ObjectProvider<GrantRemovalApprovalHandler> grantRemovalHandlerProvider;
    @Autowired(required = false)
    private ProvisioningTaskRepository provisioningTaskRepository;
    @Autowired(required = false)
    private AccessGrantRepository accessGrantRepository;
    @Autowired(required = false)
    private ObjectProvider<AccessGrantService> accessGrantServiceProvider;
    @Autowired(required = false)
    private EmployeeStatusService employeeStatusService;

    public ApprovalService(ApprovalRequestRepository approvalRequestRepository,
                           EmployeeRepository employeeRepository,
                           UserRepository userRepository,
                           PolicyRepository policyRepository,
                           PolicyEvaluationService policyEvaluationService,
                           AccessControlService accessControlService,
                           AuditService auditService,
                           ObjectMapper objectMapper,
                           ObjectProvider<ProvisioningPlanDispatcher> planDispatcherProvider) {
        this.approvalRequestRepository = approvalRequestRepository;
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.policyRepository = policyRepository;
        this.policyEvaluationService = policyEvaluationService;
        this.accessControlService = accessControlService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.planDispatcherProvider = planDispatcherProvider;
    }

    @Transactional
    public LifecycleTriggerResponse triggerLifecycle(Long employeeId, PolicyTrigger trigger, UserPrincipal principal) {
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));

        Long managerId = employee.getManager() != null ? employee.getManager().getId() : null;
        if (!accessControlService.canAccessEmployee(principal, managerId)) {
            throw new ForbiddenException("Access denied");
        }

        User requester = userRepository.findById(principal.id()).orElse(null);
        return executeLifecyclePlan(employee, trigger, requester, principal.email(), null, false);
    }

    @Transactional
    public LifecycleTriggerResponse triggerSystemLifecycle(
            Long employeeId,
            PolicyTrigger trigger,
            String actor,
            Instant revocationDueAt,
            boolean emergency
    ) {
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        return executeLifecyclePlan(employee, trigger, null, actor, revocationDueAt, emergency);
    }

    private LifecycleTriggerResponse executeLifecyclePlan(
            Employee employee,
            PolicyTrigger trigger,
            User requester,
            String actor,
            Instant revocationDueAt,
            boolean emergency
    ) {
        if (employee.getAccountSecurityStatus() == AccountSecurityStatus.SUSPENDED && trigger != PolicyTrigger.LEAVER) {
            throw new ConflictException("Cannot trigger provisioning lifecycle while the account is suspended.");
        }
        validateTriggerTransition(employee.getStatus(), trigger);

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        List<ApprovalRequest> existingPending = approvalRequestRepository.findAllByEmployeeIdAndStatus(
                employee.getId(), ApprovalStatus.PENDING
        );
        for (ApprovalRequest stale : existingPending) {
            stale.setStatus(ApprovalStatus.CANCELLED);
            stale.setDecidedAt(now);
            stale.setDecisionReason("Superseded by new " + trigger + " lifecycle trigger");
            approvalRequestRepository.save(stale);
        }

        PolicySimulationRequest.Subject subject = new PolicySimulationRequest.Subject(
                employee.getDepartment(),
                employee.getJobRole(),
                employee.getEmploymentType(),
                employee.getLocation()
        );
        var allPolicies = policyRepository.findAllByOrderByPriorityAscIdAsc();
        PolicySimulationResponse plan = buildEffectivePlan(employee, trigger, subject, allPolicies, now, revocationDueAt, emergency);

        long nextPlanVersion = (employee.getPlanVersion() != null ? employee.getPlanVersion() : 0L) + 1L;
        employee.setPlanVersion(nextPlanVersion);

        if (trigger == PolicyTrigger.LEAVER && provisioningTaskRepository != null) {
            List<ProvisioningTask> openTasks = provisioningTaskRepository.findAllByEmployeeIdAndStatusIn(
                    employee.getId(),
                    List.of(ProvisioningTaskStatus.PENDING, ProvisioningTaskStatus.FAILED_RETRYING)
            );
            for (ProvisioningTask openTask : openTasks) {
                openTask.setStatus(ProvisioningTaskStatus.CANCELLED);
                openTask.setLockedUntil(null);
                openTask.setErrorCode("SUPERSEDED_BY_LEAVER");
                openTask.setErrorMessage("Cancelled because LEAVER lifecycle v" + nextPlanVersion + " started");
                provisioningTaskRepository.save(openTask);
            }
        }

        // Routine LEAVER revocations must never be blocked by manager approval.
        boolean requiresApproval = trigger != PolicyTrigger.LEAVER && plan.requiresApproval();

        if (requiresApproval) {
            // For MOVER, immediately dispatch any REMOVED revocations + non-grant actions before gating ADDED grants
            if (trigger == PolicyTrigger.MOVER) {
                PolicySimulationResponse immediateMoverPlan = extractImmediateMoverActions(plan);
                if (!immediateMoverPlan.actions().isEmpty()) {
                    dispatchIfAvailable(employee, immediateMoverPlan, null, actor);
                }
            }

            PolicySimulationResponse approvalPlan = trigger == PolicyTrigger.MOVER
                    ? extractApprovalMoverActions(plan)
                    : plan;

            ApprovalRequest req = new ApprovalRequest();
            req.setEmployee(employee);
            req.setRequestedByUser(requester);
            req.setLifecycleAction(trigger);
            req.setStatus(ApprovalStatus.PENDING);
            req.setPlanVersion(nextPlanVersion);
            req.setPlanJson(serializePlan(approvalPlan));
            req.setNonce(UUID.randomUUID().toString());
            req.setTokenHash(sha256Hex(UUID.randomUUID().toString() + ":" + req.getNonce()));
            req.setExpiresAt(now.plus(APPROVAL_TTL_HOURS, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MICROS));

            setEmployeeStatus(employee, EmployeeStatus.PENDING_APPROVAL, actor, "approval_required_" + trigger.name());
            ApprovalRequest savedReq = approvalRequestRepository.save(req);

            auditService.record(
                    actor,
                    "APPROVAL_REQUESTED",
                    "APPROVAL_REQUEST",
                    String.valueOf(savedReq.getId()),
                    Map.of(
                            "employeeId", employee.getId(),
                            "trigger", trigger.name(),
                            "planVersion", nextPlanVersion,
                            "actionCount", approvalPlan.actions().size()
                    )
            );

            if (notificationService != null) {
                if (employee.getManager() != null) {
                    notificationService.notifyUser(
                            employee.getManager().getId(),
                            "APPROVAL_PENDING",
                            "Approval needed: " + employee.getName(),
                            trigger.name() + " lifecycle plan v" + nextPlanVersion + " awaits your decision.",
                            "APPROVAL",
                            savedReq.getId(),
                            "approval:pending:" + savedReq.getId()
                    );
                }
                notificationService.notifyHrAdmins(
                        "APPROVAL_PENDING",
                        "Approval needed: " + employee.getName(),
                        trigger.name() + " lifecycle plan v" + nextPlanVersion + " awaits review.",
                        "APPROVAL",
                        savedReq.getId(),
                        "approval:pending:" + savedReq.getId()
                );
            }
            if (recoveryEmailService != null && employee.getManager() != null) {
                recoveryEmailService.sendLifecycleEmail(
                        employee.getManager().getEmail(),
                        "Orchestrator — Approval needed for " + employee.getName(),
                        "Manager Approval Required",
                        trigger.name() + " lifecycle plan v" + nextPlanVersion + " for " + employee.getName()
                                + " (" + employee.getEmail() + ") is awaiting your review in Orchestrator."
                );
            }

            return new LifecycleTriggerResponse(
                    employee.getId(),
                    employee.getStatus(),
                    nextPlanVersion,
                    savedReq.getId(),
                    0,
                    true
            );
        }

        EmployeeStatus initialStatus = trigger == PolicyTrigger.LEAVER
                ? EmployeeStatus.AUTO_REVOKING
                : EmployeeStatus.PROVISIONING;
        setEmployeeStatus(employee, initialStatus, actor, "lifecycle_triggered_" + trigger.name());

        int tasksCreated = dispatchIfAvailable(employee, plan, null, actor);

        if (trigger == PolicyTrigger.LEAVER && notificationService != null) {
            String title = (emergency ? "Emergency offboarding: " : "Offboarding started: ") + employee.getName();
            String msg = "Automated revocation plan v" + nextPlanVersion + " queued " + tasksCreated + " task(s).";
            String dedupe = "leaver:v" + nextPlanVersion + ":" + employee.getId();
            notificationService.notifyHrAdmins("LEAVER_INITIATED", title, msg, "EMPLOYEE", employee.getId(), dedupe);
            if (employee.getManager() != null) {
                notificationService.notifyUser(employee.getManager().getId(), "LEAVER_INITIATED", title, msg, "EMPLOYEE", employee.getId(), dedupe);
            }
        }

        if (tasksCreated == 0 && employeeStatusService != null) {
            employeeStatusService.recomputeStatus(employee, actor);
        }

        auditService.record(
                actor,
                "LIFECYCLE_TRIGGERED",
                "EMPLOYEE",
                String.valueOf(employee.getId()),
                Map.of(
                        "trigger", trigger.name(),
                        "planVersion", nextPlanVersion,
                        "requiresApproval", false,
                        "tasksCreated", tasksCreated,
                        "emergency", emergency
                )
        );

        return new LifecycleTriggerResponse(
                employee.getId(),
                employee.getStatus(),
                nextPlanVersion,
                null,
                tasksCreated,
                false
        );
    }

    private PolicySimulationResponse buildEffectivePlan(
            Employee employee,
            PolicyTrigger trigger,
            PolicySimulationRequest.Subject subject,
            List<com.ulo.policies.Policy> allPolicies,
            Instant now,
            Instant revocationDueAt,
            boolean emergency
    ) {
        if (trigger == PolicyTrigger.LEAVER) {
            if (employee.getRevocationDueAt() == null || emergency) {
                employee.setRevocationDueAt(revocationDueAt != null ? revocationDueAt.truncatedTo(ChronoUnit.MICROS) : now);
            }
            PolicySimulationResponse policyPlan = policyEvaluationService.evaluate(PolicyTrigger.LEAVER, subject, allPolicies);
            List<PolicySimulationResponse.SimulatedAction> merged = new ArrayList<>(policyPlan.actions());
            Set<String> seen = new LinkedHashSet<>();
            for (var a : merged) {
                seen.add(a.app().name() + ":" + a.type().name() + ":" + extractEntitlementKey(a.params(), a.type()));
            }
            if (accessGrantRepository != null) {
                List<AccessGrant> activeOrPending = accessGrantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(employee.getId())
                        .stream()
                        .filter(g -> g.getStatus() == AccessGrantStatus.ACTIVE || g.getStatus() == AccessGrantStatus.PENDING_USER)
                        .toList();
                for (AccessGrant grant : activeOrPending) {
                    PolicyActionType revokeOp = switch (grant.getTargetSystem()) {
                        case GITHUB -> PolicyActionType.REMOVE_FROM_TEAM;
                        case DISCORD -> PolicyActionType.REMOVE_ROLE;
                        default -> null;
                    };
                    if (revokeOp == null) {
                        continue;
                    }
                    String dedupe = grant.getTargetSystem().name() + ":" + revokeOp.name() + ":" + grant.getEntitlementKey();
                    if (seen.add(dedupe)) {
                        Map<String, String> params = new LinkedHashMap<>();
                        if (grant.getTargetSystem() == PolicyApp.GITHUB) {
                            params.put("team", grant.getEntitlementKey());
                        } else {
                            params.put("role", grant.getEntitlementKey());
                        }
                        if (grant.getStatus() == AccessGrantStatus.PENDING_USER) {
                            params.put("invalidateInvite", "true");
                        }
                        merged.add(new PolicySimulationResponse.SimulatedAction(
                                grant.getTargetSystem(), revokeOp, params, List.of()
                        ));
                    }
                }
            }
            return new PolicySimulationResponse(
                    policyPlan.matchedPolicies(),
                    policyPlan.unmatchedPolicies(),
                    merged,
                    false,
                    policyPlan.defaultExpiryDays(),
                    policyPlan.warnings()
            );
        }

        if (trigger == PolicyTrigger.MOVER && accessGrantRepository != null) {
            List<AccessGrant> currentGrants = accessGrantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(employee.getId())
                    .stream()
                    .filter(g -> g.getStatus() == AccessGrantStatus.ACTIVE || g.getStatus() == AccessGrantStatus.PENDING_USER)
                    .toList();

            PolicySimulationResponse joinerPlan = policyEvaluationService.evaluate(PolicyTrigger.JOINER, subject, allPolicies);
            PolicySimulationResponse moverPlan = policyEvaluationService.evaluate(PolicyTrigger.MOVER, subject, allPolicies);

            Map<String, PolicySimulationResponse.SimulatedAction> desiredGrants = new LinkedHashMap<>();
            List<PolicySimulationResponse.SimulatedAction> nonGrantMoverActions = new ArrayList<>();
            for (var action : joinerPlan.actions()) {
                if (isGrantAction(action.type())) {
                    String key = action.app().name() + ":" + extractEntitlementKey(action.params(), action.type());
                    desiredGrants.putIfAbsent(key, action);
                }
            }
            for (var action : moverPlan.actions()) {
                if (isGrantAction(action.type())) {
                    String key = action.app().name() + ":" + extractEntitlementKey(action.params(), action.type());
                    desiredGrants.putIfAbsent(key, action);
                } else if (!isRevokeAction(action.type())) {
                    nonGrantMoverActions.add(action);
                }
            }

            Set<String> currentKeys = new LinkedHashSet<>();
            List<PolicySimulationResponse.SimulatedAction> diffActions = new ArrayList<>();
            for (AccessGrant current : currentGrants) {
                String key = current.getTargetSystem().name() + ":" + current.getEntitlementKey();
                currentKeys.add(key);
                if (!desiredGrants.containsKey(key)) {
                    PolicyActionType revokeOp = current.getTargetSystem() == PolicyApp.GITHUB
                            ? PolicyActionType.REMOVE_FROM_TEAM
                            : (current.getTargetSystem() == PolicyApp.DISCORD ? PolicyActionType.REMOVE_ROLE : null);
                    if (revokeOp != null) {
                        Map<String, String> params = new LinkedHashMap<>();
                        params.put(current.getTargetSystem() == PolicyApp.GITHUB ? "team" : "role", current.getEntitlementKey());
                        if (current.getStatus() == AccessGrantStatus.PENDING_USER) {
                            params.put("invalidateInvite", "true");
                        }
                        diffActions.add(new PolicySimulationResponse.SimulatedAction(
                                current.getTargetSystem(), revokeOp, params, List.of()
                        ));
                    }
                }
            }

            boolean addedRequiresApproval = false;
            for (var entry : desiredGrants.entrySet()) {
                if (!currentKeys.contains(entry.getKey())) {
                    diffActions.add(entry.getValue());
                    if (moverPlan.requiresApproval() || joinerPlan.requiresApproval()) {
                        addedRequiresApproval = true;
                    }
                }
            }
            diffActions.addAll(nonGrantMoverActions);

            List<PolicySimulationResponse.MatchedPolicy> matchedPolicies = new ArrayList<>(joinerPlan.matchedPolicies());
            matchedPolicies.addAll(moverPlan.matchedPolicies());
            List<PolicySimulationResponse.UnmatchedPolicy> unmatchedPolicies = new ArrayList<>(moverPlan.unmatchedPolicies());
            return new PolicySimulationResponse(
                    matchedPolicies.stream().distinct().toList(),
                    unmatchedPolicies,
                    diffActions,
                    addedRequiresApproval,
                    moverPlan.defaultExpiryDays() != null ? moverPlan.defaultExpiryDays() : joinerPlan.defaultExpiryDays(),
                    moverPlan.warnings()
            );
        }

        return policyEvaluationService.evaluate(trigger, subject, allPolicies);
    }

    private PolicySimulationResponse extractImmediateMoverActions(PolicySimulationResponse plan) {
        List<PolicySimulationResponse.SimulatedAction> immediate = plan.actions().stream()
                .filter(a -> isRevokeAction(a.type()) || !isGrantAction(a.type()))
                .toList();
        return new PolicySimulationResponse(plan.matchedPolicies(), plan.unmatchedPolicies(), immediate, false, plan.defaultExpiryDays(), plan.warnings());
    }

    private PolicySimulationResponse extractApprovalMoverActions(PolicySimulationResponse plan) {
        List<PolicySimulationResponse.SimulatedAction> gated = plan.actions().stream()
                .filter(a -> isGrantAction(a.type()))
                .toList();
        return new PolicySimulationResponse(plan.matchedPolicies(), plan.unmatchedPolicies(), gated, plan.requiresApproval(), plan.defaultExpiryDays(), plan.warnings());
    }

    private boolean isGrantAction(PolicyActionType type) {
        return type == PolicyActionType.ADD_TO_TEAM || type == PolicyActionType.ASSIGN_ROLE;
    }

    private boolean isRevokeAction(PolicyActionType type) {
        return type == PolicyActionType.REMOVE_FROM_TEAM || type == PolicyActionType.REMOVE_ROLE || type == PolicyActionType.KICK;
    }

    private String extractEntitlementKey(Map<String, String> params, PolicyActionType type) {
        if (params != null && !params.isEmpty()) {
            return params.values().iterator().next();
        }
        return type.name();
    }

    private void setEmployeeStatus(Employee employee, EmployeeStatus status, String actor, String reason) {
        if (employeeStatusService != null) {
            employeeStatusService.transitionStatus(employee, status, actor, reason);
        } else {
            employee.setStatus(status);
            employeeRepository.save(employee);
        }
    }

    @Transactional(readOnly = true)
    public List<ApprovalResponse> listApprovals(ApprovalStatus status, UserPrincipal principal) {
        List<ApprovalRequest> rows;
        if (principal.role() == Role.HR_ADMIN) {
            rows = status != null
                    ? approvalRequestRepository.findAllByStatusOrderByCreatedAtDesc(status)
                    : approvalRequestRepository.findAllByOrderByCreatedAtDesc();
        } else {
            rows = status != null
                    ? approvalRequestRepository.findByEmployeeManagerIdAndStatusOrderByCreatedAtDesc(principal.id(), status)
                    : approvalRequestRepository.findByEmployeeManagerIdOrderByCreatedAtDesc(principal.id());
        }
        return rows.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ApprovalResponse getApproval(Long id, UserPrincipal principal) {
        ApprovalRequest req = approvalRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Approval request not found"));
        authorizeApprovalAccess(req, principal);
        return toResponse(req);
    }

    @Transactional(noRollbackFor = ConflictException.class)
    public ApprovalResponse approve(Long id, ApprovalDecisionRequest decision, UserPrincipal principal) {
        ApprovalRequest req = approvalRequestRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Approval request not found"));
        authorizeApprovalAccess(req, principal);
        ensurePendingAndNotExpired(req, principal);

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        User approver = userRepository.findById(principal.id()).orElse(null);

        req.setStatus(ApprovalStatus.APPROVED);
        req.setApproverUser(approver);
        req.setDecidedAt(now);
        req.setDecisionReason(decision != null ? trimToNull(decision.reason()) : null);
        approvalRequestRepository.save(req);

        Employee employee = req.getEmployee();
        if (req.getTargetGrantId() == null
                && req.getLifecycleAction() != PolicyTrigger.LEAVER
                && employee.getAccountSecurityStatus() == AccountSecurityStatus.SUSPENDED) {
            throw new ConflictException("Cannot approve access provisioning while the account is suspended.");
        }
        int tasksCreated = 0;
        if (req.getTargetGrantId() != null) {
            GrantRemovalApprovalHandler handler = grantRemovalHandlerProvider != null
                    ? grantRemovalHandlerProvider.getIfAvailable()
                    : null;
            if (handler != null) {
                handler.onGrantRemovalApproved(req.getTargetGrantId(), req, principal);
                tasksCreated = 1;
            }
        } else {
            employee.setStatus(
                    req.getLifecycleAction() == PolicyTrigger.LEAVER
                            ? EmployeeStatus.AUTO_REVOKING
                            : EmployeeStatus.PROVISIONING
            );
            employeeRepository.save(employee);

            PolicySimulationResponse plan = deserializePlan(req.getPlanJson());
            tasksCreated = dispatchIfAvailable(employee, plan, req.getId(), principal.email());
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("approvalId", req.getId());
        payload.put("employeeId", employee.getId());
        payload.put("planVersion", req.getPlanVersion());
        payload.put("tasksCreated", tasksCreated);
        auditService.record(principal.email(), "APPROVAL_APPROVED", "APPROVAL_REQUEST", String.valueOf(req.getId()), payload);

        if (notificationService != null) {
            notificationService.notifyHrAdmins(
                    "APPROVAL_APPROVED",
                    "Approval approved: " + employee.getName(),
                    req.getLifecycleAction().name() + " request approved by " + principal.name() + ".",
                    "APPROVAL",
                    req.getId(),
                    "approval:approved:" + req.getId()
            );
        }
        notifyHrAdminsByEmail(
                "Orchestrator — Approval approved for " + employee.getName(),
                "Lifecycle Approval Granted",
                req.getLifecycleAction().name() + " request for " + employee.getName()
                        + " (" + employee.getEmail() + ") was approved by " + principal.name() + "."
        );

        return toResponse(req);
    }

    @Transactional(noRollbackFor = ConflictException.class)
    public ApprovalResponse reject(Long id, ApprovalDecisionRequest decision, UserPrincipal principal) {
        ApprovalRequest req = approvalRequestRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Approval request not found"));
        authorizeApprovalAccess(req, principal);
        ensurePendingAndNotExpired(req, principal);

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        User approver = userRepository.findById(principal.id()).orElse(null);

        req.setStatus(ApprovalStatus.REJECTED);
        req.setApproverUser(approver);
        req.setDecidedAt(now);
        req.setDecisionReason(decision != null ? trimToNull(decision.reason()) : null);
        approvalRequestRepository.save(req);

        Employee employee = req.getEmployee();
        if (req.getTargetGrantId() != null) {
            GrantRemovalApprovalHandler handler = grantRemovalHandlerProvider != null
                    ? grantRemovalHandlerProvider.getIfAvailable()
                    : null;
            if (handler != null) {
                handler.onGrantRemovalRejected(req.getTargetGrantId(), req, principal);
            }
        } else {
            employee.setStatus(
                    req.getLifecycleAction() == PolicyTrigger.MOVER
                            ? EmployeeStatus.CHANGE_REQUIRES_REVIEW
                            : EmployeeStatus.DRAFT
            );
            employeeRepository.save(employee);
        }

        auditService.record(
                principal.email(),
                "APPROVAL_REJECTED",
                "APPROVAL_REQUEST",
                String.valueOf(req.getId()),
                Map.of("approvalId", req.getId(), "employeeId", employee.getId(), "planVersion", req.getPlanVersion())
        );

        if (notificationService != null) {
            notificationService.notifyHrAdmins(
                    "APPROVAL_REJECTED",
                    "Approval rejected: " + employee.getName(),
                    req.getLifecycleAction().name() + " request rejected by " + principal.name() + ".",
                    "EMPLOYEE",
                    employee.getId(),
                    "approval:rejected:" + req.getId()
            );
        }
        notifyHrAdminsByEmail(
                "Orchestrator — Approval rejected for " + employee.getName(),
                "Lifecycle Approval Rejected",
                req.getLifecycleAction().name() + " request for " + employee.getName()
                        + " (" + employee.getEmail() + ") was rejected by " + principal.name() + "."
        );

        return toResponse(req);
    }

    @Transactional(noRollbackFor = ConflictException.class)
    public ApprovalResponse cancel(Long id, ApprovalDecisionRequest decision, UserPrincipal principal) {
        ApprovalRequest req = approvalRequestRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Approval request not found"));
        authorizeApprovalAccess(req, principal);

        if (req.getStatus() == ApprovalStatus.CANCELLED) {
            return toResponse(req);
        }
        if (req.getStatus() != ApprovalStatus.PENDING && req.getStatus() != ApprovalStatus.APPROVED) {
            throw new ConflictException("Approval request is already " + req.getStatus() + " and cannot be cancelled.");
        }

        ApprovalStatus previousStatus = req.getStatus();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        User actor = userRepository.findById(principal.id()).orElse(null);
        Employee employee = req.getEmployee();
        String reason = decision != null ? trimToNull(decision.reason()) : null;

        List<Long> cancelledTaskIds = new ArrayList<>();
        if (previousStatus == ApprovalStatus.APPROVED && provisioningTaskRepository != null) {
            List<ProvisioningTask> tasks = provisioningTaskRepository.findAllByApprovalRequestIdForUpdate(req.getId());
            for (ProvisioningTask task : tasks) {
                if (task.getStatus() == ProvisioningTaskStatus.RUNNING) {
                    throw new ConflictException(
                            "Provisioning is currently running for this approval. Wait for completion and revoke active access if needed."
                    );
                }
                if (task.getStatus() == ProvisioningTaskStatus.DONE && accessGrantRepository != null) {
                    boolean activeGrantExists = accessGrantRepository
                            .findFirstByEmployeeIdAndTargetSystemAndEntitlementKeyAndStatusIn(
                                    employee.getId(),
                                    task.getTargetSystem(),
                                    task.getEntitlementKey(),
                                    List.of(AccessGrantStatus.ACTIVE)
                            )
                            .isPresent();
                    if (activeGrantExists) {
                        throw new ConflictException(
                                "Access has already been provisioned. Use Revoke Access instead."
                        );
                    }
                }
            }

            RevocationInitiatorType initiatorType = principal.role() == Role.HR_ADMIN
                    ? RevocationInitiatorType.HR_ADMIN_INITIATED_REVOCATION
                    : RevocationInitiatorType.MANAGER_INITIATED_REVOCATION;
            AccessGrantService grantService = accessGrantServiceProvider != null
                    ? accessGrantServiceProvider.getIfAvailable()
                    : null;

            for (ProvisioningTask task : tasks) {
                if (task.getStatus() == ProvisioningTaskStatus.PENDING
                        || task.getStatus() == ProvisioningTaskStatus.FAILED_RETRYING
                        || task.getStatus() == ProvisioningTaskStatus.DEAD) {
                    task.setStatus(ProvisioningTaskStatus.CANCELLED);
                    task.setLockedUntil(null);
                    task.setErrorCode("APPROVAL_CANCELLED");
                    task.setErrorMessage(reason != null ? reason : "Cancelled by approver before provisioning completed.");
                    provisioningTaskRepository.save(task);
                    cancelledTaskIds.add(task.getId());

                    auditService.record(
                            principal.email(),
                            "PROVISIONING_TASK_CANCELLED",
                            "PROVISIONING_TASK",
                            String.valueOf(task.getId()),
                            Map.of(
                                    "approvalId", req.getId(),
                                    "employeeId", employee.getId(),
                                    "reason", reason != null ? reason : "approver_cancelled"
                            )
                    );
                }

                if (accessGrantRepository != null && grantService != null) {
                    accessGrantRepository
                            .findFirstByEmployeeIdAndTargetSystemAndEntitlementKeyAndStatusIn(
                                    employee.getId(),
                                    task.getTargetSystem(),
                                    task.getEntitlementKey(),
                                    List.of(AccessGrantStatus.PENDING_USER)
                            )
                            .ifPresent(pendingGrant -> grantService.initiateGrantRevocation(
                                    pendingGrant.getId(),
                                    initiatorType,
                                    principal,
                                    reason != null ? reason : "Pending invitation cancelled by approver"
                            ));
                }
            }
        }

        req.setStatus(ApprovalStatus.CANCELLED);
        req.setApproverUser(actor);
        req.setDecidedAt(now);
        req.setDecisionReason(reason);
        approvalRequestRepository.save(req);

        recomputeEmployeeStatusAfterCancel(employee, previousStatus);

        Map<String, Object> auditPayload = new LinkedHashMap<>();
        auditPayload.put("approvalId", req.getId());
        auditPayload.put("employeeId", employee.getId());
        auditPayload.put("actorRole", principal.role().name());
        auditPayload.put("previousStatus", previousStatus.name());
        auditPayload.put("newStatus", ApprovalStatus.CANCELLED.name());
        auditPayload.put("cancelledTaskIds", cancelledTaskIds);
        if (reason != null) {
            auditPayload.put("reason", reason);
        }
        auditService.record(
                principal.email(),
                previousStatus == ApprovalStatus.APPROVED ? "APPROVAL_POST_APPROVAL_CANCELLED" : "APPROVAL_CANCELLED",
                "APPROVAL_REQUEST",
                String.valueOf(req.getId()),
                auditPayload
        );

        return toResponse(req);
    }

    private void recomputeEmployeeStatusAfterCancel(Employee employee, ApprovalStatus previousStatus) {
        if (previousStatus == ApprovalStatus.PENDING) {
            if (employee.getStatus() == EmployeeStatus.PENDING_APPROVAL) {
                employee.setStatus(EmployeeStatus.DRAFT);
                employeeRepository.save(employee);
            }
            return;
        }
        if (employee.getStatus() != EmployeeStatus.PROVISIONING || provisioningTaskRepository == null) {
            return;
        }
        List<ProvisioningTask> remaining = provisioningTaskRepository.findAllByEmployeeIdAndStatusIn(
                employee.getId(),
                List.of(
                        ProvisioningTaskStatus.PENDING,
                        ProvisioningTaskStatus.RUNNING,
                        ProvisioningTaskStatus.FAILED_RETRYING
                )
        );
        if (!remaining.isEmpty()) {
            return;
        }
        boolean hasActiveGrants = accessGrantRepository != null
                && accessGrantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(employee.getId())
                .stream()
                .anyMatch(g -> g.getStatus() == AccessGrantStatus.ACTIVE);
        employee.setStatus(hasActiveGrants ? EmployeeStatus.PROVISIONED : EmployeeStatus.DRAFT);
        employeeRepository.save(employee);
    }

    private void authorizeApprovalAccess(ApprovalRequest req, UserPrincipal principal) {
        Long managerId = req.getEmployee().getManager() != null ? req.getEmployee().getManager().getId() : null;
        if (!accessControlService.canAccessEmployee(principal, managerId)) {
            throw new ForbiddenException("Access denied");
        }
    }

    private void ensurePendingAndNotExpired(ApprovalRequest req, UserPrincipal principal) {
        if (req.getStatus() != ApprovalStatus.PENDING) {
            throw new ConflictException("Approval request is already " + req.getStatus());
        }
        if (req.getExpiresAt() != null && !req.getExpiresAt().isAfter(Instant.now())) {
            req.setStatus(ApprovalStatus.EXPIRED);
            req.setDecidedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
            approvalRequestRepository.save(req);
            auditService.record(
                    principal.email(),
                    "APPROVAL_EXPIRED",
                    "APPROVAL_REQUEST",
                    String.valueOf(req.getId()),
                    Map.of("approvalId", req.getId(), "employeeId", req.getEmployee().getId())
            );
            throw new ConflictException("Approval request has expired");
        }
    }

    private void validateTriggerTransition(EmployeeStatus currentStatus, PolicyTrigger trigger) {
        if (currentStatus == EmployeeStatus.REVOKED) {
            throw new BadRequestException("Cannot trigger lifecycle actions on a REVOKED employee");
        }
        if (trigger == PolicyTrigger.JOINER
                && currentStatus != EmployeeStatus.DRAFT
                && currentStatus != EmployeeStatus.PARTIAL_FAILURE) {
            throw new BadRequestException("JOINER trigger is only valid from DRAFT or PARTIAL_FAILURE status");
        }
        if (trigger == PolicyTrigger.MOVER
                && currentStatus != EmployeeStatus.PROVISIONED
                && currentStatus != EmployeeStatus.CHANGE_REQUIRES_REVIEW
                && currentStatus != EmployeeStatus.PARTIAL_FAILURE) {
            throw new BadRequestException("MOVER trigger is only valid from PROVISIONED, CHANGE_REQUIRES_REVIEW, or PARTIAL_FAILURE status");
        }
    }

    private int dispatchIfAvailable(Employee employee, PolicySimulationResponse plan, Long approvalId, String actor) {
        ProvisioningPlanDispatcher dispatcher = planDispatcherProvider.getIfAvailable();
        if (dispatcher == null || plan == null) {
            return 0;
        }
        return dispatcher.dispatchPlan(employee, plan, approvalId, actor);
    }

    private ApprovalResponse toResponse(ApprovalRequest req) {
        Employee emp = req.getEmployee();
        List<ProvisioningTask> tasks = provisioningTaskRepository != null
                ? provisioningTaskRepository.findAllByApprovalRequestId(req.getId())
                : List.of();
        String provisioningStatus = summarizeProvisioningStatus(tasks);
        List<ApprovalResponse.LinkedGrantSummary> linkedGrants = resolveLinkedGrants(req, emp, tasks);
        List<String> availableActions = computeAvailableActions(req.getStatus(), provisioningStatus, linkedGrants);

        return new ApprovalResponse(
                req.getId(),
                emp.getId(),
                emp.getName(),
                emp.getEmail(),
                req.getLifecycleAction(),
                req.getStatus(),
                req.getPlanVersion(),
                deserializePlan(req.getPlanJson()),
                req.getRequestedByUser() != null ? req.getRequestedByUser().getName() : null,
                req.getApproverUser() != null ? req.getApproverUser().getName() : null,
                req.getDecisionReason(),
                req.getExpiresAt(),
                req.getDecidedAt(),
                req.getCreatedAt(),
                req.getTargetGrantId(),
                provisioningStatus,
                linkedGrants,
                availableActions
        );
    }

    private String summarizeProvisioningStatus(List<ProvisioningTask> tasks) {
        if (tasks == null || tasks.isEmpty()) {
            return "NONE";
        }
        if (tasks.stream().anyMatch(t -> t.getStatus() == ProvisioningTaskStatus.RUNNING)) {
            return "RUNNING";
        }
        if (tasks.stream().anyMatch(t -> t.getStatus() == ProvisioningTaskStatus.PENDING)) {
            return "PENDING";
        }
        if (tasks.stream().anyMatch(t -> t.getStatus() == ProvisioningTaskStatus.FAILED_RETRYING)) {
            return "FAILED_RETRYING";
        }
        if (tasks.stream().anyMatch(t -> t.getStatus() == ProvisioningTaskStatus.DEAD)) {
            return "DEAD";
        }
        if (tasks.stream().allMatch(t -> t.getStatus() == ProvisioningTaskStatus.DONE)) {
            return "DONE";
        }
        if (tasks.stream().allMatch(t -> t.getStatus() == ProvisioningTaskStatus.CANCELLED)) {
            return "CANCELLED";
        }
        return "PARTIAL";
    }

    private List<ApprovalResponse.LinkedGrantSummary> resolveLinkedGrants(
            ApprovalRequest req,
            Employee emp,
            List<ProvisioningTask> tasks
    ) {
        if (accessGrantRepository == null) {
            return List.of();
        }
        Map<Long, ApprovalResponse.LinkedGrantSummary> byGrantId = new LinkedHashMap<>();
        if (req.getTargetGrantId() != null) {
            accessGrantRepository.findById(req.getTargetGrantId()).ifPresent(g ->
                    byGrantId.put(g.getId(), toLinkedGrantSummary(g))
            );
        }
        List<AccessGrant> employeeGrants = accessGrantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(emp.getId());
        for (ProvisioningTask task : tasks) {
            for (AccessGrant g : employeeGrants) {
                if (g.getTargetSystem() == task.getTargetSystem()
                        && g.getEntitlementKey().equalsIgnoreCase(task.getEntitlementKey())) {
                    byGrantId.putIfAbsent(g.getId(), toLinkedGrantSummary(g));
                }
            }
        }
        return List.copyOf(byGrantId.values());
    }

    private ApprovalResponse.LinkedGrantSummary toLinkedGrantSummary(AccessGrant g) {
        return new ApprovalResponse.LinkedGrantSummary(
                g.getId(),
                g.getTargetSystem(),
                g.getEntitlementKey(),
                g.getStatus(),
                g.getRevocationStatus(),
                g.getRevocationTaskId(),
                g.getRevocationReason()
        );
    }

    private List<String> computeAvailableActions(
            ApprovalStatus approvalStatus,
            String provisioningStatus,
            List<ApprovalResponse.LinkedGrantSummary> linkedGrants
    ) {
        Set<String> actions = new LinkedHashSet<>();
        if (approvalStatus == ApprovalStatus.PENDING) {
            actions.add("APPROVE");
            actions.add("REJECT");
            return List.copyOf(actions);
        }
        if (approvalStatus != ApprovalStatus.APPROVED) {
            return List.of();
        }

        boolean hasActiveGrant = linkedGrants.stream().anyMatch(g ->
                g.status() == AccessGrantStatus.ACTIVE
                        && g.revocationStatus() != RevocationOperationStatus.REQUESTED
                        && g.revocationStatus() != RevocationOperationStatus.QUEUED
                        && g.revocationStatus() != RevocationOperationStatus.EXECUTING
        );
        boolean hasPendingUserGrant = linkedGrants.stream().anyMatch(g ->
                g.status() == AccessGrantStatus.PENDING_USER
                        && g.revocationStatus() != RevocationOperationStatus.REQUESTED
                        && g.revocationStatus() != RevocationOperationStatus.QUEUED
                        && g.revocationStatus() != RevocationOperationStatus.EXECUTING
        );
        boolean hasFailedRevocation = linkedGrants.stream().anyMatch(g ->
                g.status() != AccessGrantStatus.REVOKED
                        && g.revocationStatus() == RevocationOperationStatus.FAILED
        );

        if ("RUNNING".equals(provisioningStatus)) {
            actions.add("PROVISIONING_RUNNING");
        } else if (!hasActiveGrant && ("NONE".equals(provisioningStatus)
                || "PENDING".equals(provisioningStatus)
                || "FAILED_RETRYING".equals(provisioningStatus)
                || "DEAD".equals(provisioningStatus))) {
            actions.add("CANCEL_APPROVAL");
        }

        if (hasPendingUserGrant) {
            actions.add("CANCEL_INVITATION");
        }
        if (hasActiveGrant) {
            actions.add("REVOKE_ACCESS");
        }
        if (hasFailedRevocation) {
            actions.add("RETRY_REVOCATION");
        }
        return List.copyOf(actions);
    }

    private String serializePlan(PolicySimulationResponse plan) {
        try {
            return objectMapper.writeValueAsString(plan);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize lifecycle plan", ex);
        }
    }

    private PolicySimulationResponse deserializePlan(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, PolicySimulationResponse.class);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private void notifyHrAdminsByEmail(String subject, String heading, String bodyText) {
        if (recoveryEmailService == null || !recoveryEmailService.isConfigured()) {
            return;
        }
        for (User admin : userRepository.findAllByRoleOrderByNameAsc(Role.HR_ADMIN)) {
            if (admin.isActive()) {
                recoveryEmailService.sendLifecycleEmail(admin.getEmail(), subject, heading, bodyText);
            }
        }
    }

    @Transactional
    public int expireOverduePendingRequests(Instant now) {
        List<ApprovalRequest> overdue = approvalRequestRepository
                .findAllByStatusAndExpiresAtBefore(ApprovalStatus.PENDING, now);
        int expiredCount = 0;
        for (ApprovalRequest candidate : overdue) {
            ApprovalRequest req = approvalRequestRepository.findByIdForUpdate(candidate.getId()).orElse(null);
            if (req == null || req.getStatus() != ApprovalStatus.PENDING) {
                continue;
            }
            if (req.getExpiresAt() != null && req.getExpiresAt().isAfter(now)) {
                continue;
            }
            req.setStatus(ApprovalStatus.EXPIRED);
            req.setDecidedAt(now.truncatedTo(ChronoUnit.MICROS));
            if (req.getDecisionReason() == null || req.getDecisionReason().isBlank()) {
                req.setDecisionReason("Expired after 48-hour approval window");
            }
            approvalRequestRepository.save(req);
            if (req.getTargetGrantId() == null && req.getEmployee().getStatus() == EmployeeStatus.PENDING_APPROVAL) {
                EmployeeStatus fallback = req.getLifecycleAction() == PolicyTrigger.MOVER
                        ? EmployeeStatus.CHANGE_REQUIRES_REVIEW
                        : EmployeeStatus.DRAFT;
                setEmployeeStatus(req.getEmployee(), fallback, "system", "approval_expired");
            }
            auditService.record(
                    "system",
                    "APPROVAL_EXPIRED",
                    "APPROVAL_REQUEST",
                    String.valueOf(req.getId()),
                    Map.of(
                            "approvalId", req.getId(),
                            "employeeId", req.getEmployee().getId(),
                            "expiredAt", now.truncatedTo(ChronoUnit.MICROS).toString()
                    )
            );
            expiredCount++;
        }
        return expiredCount;
    }

    @Transactional
    public ApprovalResponse createScheduledResourceAccessRequest(
            Long employeeId,
            PolicyApp targetSystem,
            String entitlementKey,
            String reason,
            UserPrincipal actorPrincipal
    ) {
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        if (employee.getAccountSecurityStatus() == AccountSecurityStatus.SUSPENDED) {
            throw new ConflictException("Suspended accounts cannot receive new access requests.");
        }
        if (employee.getStatus() == EmployeeStatus.REVOKED) {
            throw new BadRequestException("Cannot request access for a REVOKED employee");
        }

        PolicyActionType actionType = switch (targetSystem) {
            case GITHUB -> PolicyActionType.ADD_TO_TEAM;
            case DISCORD -> PolicyActionType.ASSIGN_ROLE;
            case EMAIL -> PolicyActionType.SEND_EMAIL;
            case SLACK -> PolicyActionType.ADD_TO_TEAM;
        };
        Map<String, String> params = switch (targetSystem) {
            case GITHUB -> Map.of("team", entitlementKey);
            case DISCORD -> Map.of("role", entitlementKey);
            case EMAIL -> Map.of("entitlement", entitlementKey);
            case SLACK -> Map.of("channel", entitlementKey);
        };
        PolicySimulationResponse plan = new PolicySimulationResponse(
                List.of(),
                List.of(),
                List.of(new PolicySimulationResponse.SimulatedAction(targetSystem, actionType, params, List.of())),
                true,
                null,
                List.of()
        );

        long nextPlanVersion = (employee.getPlanVersion() != null ? employee.getPlanVersion() : 0L) + 1L;
        employee.setPlanVersion(nextPlanVersion);
        employeeRepository.save(employee);

        User requester = actorPrincipal != null ? userRepository.findById(actorPrincipal.id()).orElse(null) : null;
        ApprovalRequest req = new ApprovalRequest();
        req.setEmployee(employee);
        req.setRequestedByUser(requester);
        req.setApproverUser(employee.getManager());
        req.setLifecycleAction(PolicyTrigger.MOVER);
        req.setStatus(ApprovalStatus.PENDING);
        req.setPlanVersion(nextPlanVersion);
        req.setPlanJson(serializePlan(plan));
        req.setDecisionReason(reason);
        req.setNonce(UUID.randomUUID().toString());
        req.setTokenHash(sha256Hex(UUID.randomUUID().toString() + ":" + req.getNonce()));
        req.setExpiresAt(Instant.now().plus(APPROVAL_TTL_HOURS, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MICROS));

        ApprovalRequest saved = approvalRequestRepository.save(req);

        auditService.record(
                actorPrincipal != null ? actorPrincipal.email() : "system",
                "APPROVAL_REQUESTED",
                "APPROVAL_REQUEST",
                String.valueOf(saved.getId()),
                Map.of(
                        "employeeId", employee.getId(),
                        "targetSystem", targetSystem.name(),
                        "entitlementKey", entitlementKey,
                        "planVersion", nextPlanVersion,
                        "expiresAt", saved.getExpiresAt().toString()
                )
        );

        String title = "Access request: " + employee.getName();
        String msg = employee.getName() + " — " + targetSystem.name() + " (" + entitlementKey + "): " + reason;
        String dedupeKey = "approval:pending:" + saved.getId();
        if (notificationService != null) {
            if (employee.getManager() != null) {
                notificationService.notifyUser(
                        employee.getManager().getId(),
                        "APPROVAL_PENDING",
                        title,
                        msg,
                        "APPROVAL",
                        saved.getId(),
                        dedupeKey
                );
            }
            notificationService.notifyHrAdmins(
                    "APPROVAL_PENDING",
                    title,
                    msg,
                    "APPROVAL",
                    saved.getId(),
                    dedupeKey
            );
        }
        return toResponse(saved);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
