package com.ulo.grants;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.approvals.ApprovalRequest;
import com.ulo.approvals.ApprovalRequestRepository;
import com.ulo.approvals.ApprovalResponse;
import com.ulo.approvals.ApprovalStatus;
import com.ulo.approvals.GrantRemovalApprovalHandler;
import com.ulo.audit.AuditService;
import com.ulo.auth.AccessControlService;
import com.ulo.auth.UserPrincipal;
import com.ulo.common.exception.BadRequestException;
import com.ulo.common.exception.ConflictException;
import com.ulo.common.exception.ForbiddenException;
import com.ulo.common.exception.ResourceNotFoundException;
import com.ulo.connectors.ConnectorProperties;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.notifications.NotificationService;
import com.ulo.policies.Policy;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.policies.PolicyEvaluationService;
import com.ulo.policies.PolicyRepository;
import com.ulo.policies.PolicySimulationRequest;
import com.ulo.policies.PolicySimulationResponse;
import com.ulo.policies.PolicyTrigger;
import com.ulo.provisioning.ConnectorOutcome;
import com.ulo.provisioning.GrantReconciliationHook;
import com.ulo.provisioning.ProvisioningService;
import com.ulo.provisioning.ProvisioningTask;
import com.ulo.provisioning.ProvisioningTaskRepository;
import com.ulo.provisioning.ProvisioningTaskStatus;
import com.ulo.users.AccountSecurityStatus;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Service
public class AccessGrantService implements GrantReconciliationHook, GrantRemovalApprovalHandler {

    private final AccessGrantRepository grantRepository;
    private final AuditService auditService;
    @Autowired(required = false)
    private AccessControlService accessControlService;
    @Autowired(required = false)
    private ObjectProvider<ProvisioningService> provisioningServiceProvider;
    @Value("${ulo.provisioning.immediate-dispatch-enabled:false}")
    private boolean immediateDispatchEnabled;
    @Autowired(required = false)
    private ProvisioningTaskRepository provisioningTaskRepository;
    @Autowired(required = false)
    private PolicyEvaluationService policyEvaluationService;
    @Autowired(required = false)
    private PolicyRepository policyRepository;
    @Autowired(required = false)
    private ApprovalRequestRepository approvalRequestRepository;
    @Autowired(required = false)
    private UserRepository userRepository;
    @Autowired(required = false)
    private NotificationService notificationService;
    @Autowired(required = false)
    private ObjectMapper objectMapper;
    @Autowired(required = false)
    private EmployeeRepository employeeRepository;
    @Autowired(required = false)
    private ConnectorProperties connectorProperties;

    public AccessGrantService(AccessGrantRepository grantRepository, AuditService auditService) {
        this.grantRepository = grantRepository;
        this.auditService = auditService;
    }

    @Override
    @Transactional
    public void onTaskSucceeded(ProvisioningTask task, Employee employee, ConnectorOutcome outcome) {
        if (task.getApprovalRequest() != null
                && (task.getApprovalRequest().getStatus() == ApprovalStatus.WITHDRAWN
                || task.getApprovalRequest().getStatus() == ApprovalStatus.DECLINED
                || task.getApprovalRequest().getStatus() == ApprovalStatus.CANCELLED)) {
            auditService.record(
                    "SYSTEM",
                    "STALE_CALLBACK_IGNORED",
                    "PROVISIONING_TASK",
                    String.valueOf(task.getId()),
                    Map.of(
                            "employeeId", employee.getId(),
                            "approvalStatus", task.getApprovalRequest().getStatus().name()
                    )
            );
            return;
        }

        PolicyActionType op = task.getOperation();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        if ((op == PolicyActionType.ADD_TO_TEAM || op == PolicyActionType.ASSIGN_ROLE || op == PolicyActionType.SEND_EMAIL || op == PolicyActionType.NOTIFY)
                && employee.getAccountSecurityStatus() == AccountSecurityStatus.SUSPENDED) {
            auditService.record(
                    "SYSTEM",
                    "STALE_CALLBACK_IGNORED_SUSPENDED",
                    "PROVISIONING_TASK",
                    String.valueOf(task.getId()),
                    Map.of("employeeId", employee.getId(), "operation", op.name())
            );
            return;
        }

        if (op == PolicyActionType.ADD_TO_TEAM || op == PolicyActionType.ASSIGN_ROLE || op == PolicyActionType.SEND_EMAIL) {
            AccessGrant grant = grantRepository
                    .findFirstByEmployeeIdAndTargetSystemAndEntitlementKeyAndStatusIn(
                            employee.getId(),
                            task.getTargetSystem(),
                            task.getEntitlementKey(),
                            List.of(AccessGrantStatus.ACTIVE, AccessGrantStatus.PENDING_USER)
                    )
                    .orElseGet(AccessGrant::new);

            String mode = outcome.simulated() ? "SIMULATED" : "REAL";
            grant.setEmployee(employee);
            grant.setTargetSystem(task.getTargetSystem());
            grant.setEntitlementKey(task.getEntitlementKey());
            grant.setExternalAccountId(outcome.externalAccountId());
            grant.setExecutionMode(mode);
            grant.setStatus(AccessGrantStatus.ACTIVE);
            grant.setGrantedAt(now);
            grant.setRevokedAt(null);
            if (employee.getExpiryDate() != null) {
                grant.setExpiresAt(employee.getExpiryDate().atStartOfDay(ZoneOffset.UTC).toInstant());
            }

            AccessGrant saved = grantRepository.save(grant);
            auditService.record(
                    "SYSTEM",
                    "GRANT_ACTIVATED",
                    "ACCESS_GRANT",
                    String.valueOf(saved.getId()),
                    Map.of(
                            "employeeId", employee.getId(),
                            "targetSystem", saved.getTargetSystem().name(),
                            "entitlementKey", saved.getEntitlementKey(),
                            "executionMode", mode,
                            "simulated", outcome.simulated()
                    )
            );
            return;
        }

        if (op == PolicyActionType.REMOVE_FROM_TEAM || op == PolicyActionType.REMOVE_ROLE) {
            grantRepository.findFirstByRevocationTaskId(task.getId())
                    .or(() -> grantRepository.findFirstByEmployeeIdAndTargetSystemAndEntitlementKeyAndStatusIn(
                            employee.getId(),
                            task.getTargetSystem(),
                            task.getEntitlementKey(),
                            List.of(AccessGrantStatus.ACTIVE, AccessGrantStatus.PENDING_USER)
                    ))
                    .ifPresent(grant -> revokeGrant(grant, now, outcome));
            return;
        }

        if (op == PolicyActionType.NOTIFY) {
            grantRepository.findFirstByRevocationTaskId(task.getId())
                    .ifPresent(grant -> revokeGrant(grant, now, outcome));
            return;
        }

        if (op == PolicyActionType.KICK) {
            List<AccessGrant> systemGrants = grantRepository.findAllByEmployeeIdAndTargetSystemAndStatusIn(
                    employee.getId(),
                    task.getTargetSystem(),
                    List.of(AccessGrantStatus.ACTIVE, AccessGrantStatus.PENDING_USER)
            );
            for (AccessGrant grant : systemGrants) {
                revokeGrant(grant, now, outcome);
            }
        }
    }

    @Override
    @Transactional
    public void onTaskRunning(ProvisioningTask task, Employee employee) {
        if (task == null || task.getId() == null) {
            return;
        }
        grantRepository.findFirstByRevocationTaskId(task.getId()).ifPresent(grant -> {
            if (grant.getRevocationStatus() == RevocationOperationStatus.QUEUED
                    || grant.getRevocationStatus() == RevocationOperationStatus.FAILED) {
                grant.setRevocationStatus(RevocationOperationStatus.EXECUTING);
                grantRepository.save(grant);
            }
        });
    }

    @Override
    @Transactional
    public void onTaskFailed(ProvisioningTask task, Employee employee, boolean dead) {
        if (task == null || task.getId() == null || !dead) {
            return;
        }
        grantRepository.findFirstByRevocationTaskId(task.getId()).ifPresent(grant -> {
            grant.setRevocationStatus(RevocationOperationStatus.FAILED);
            grantRepository.save(grant);
            auditService.record(
                    "SYSTEM",
                    "ACCESS_REVOCATION_FAILED",
                    "ACCESS_GRANT",
                    String.valueOf(grant.getId()),
                    Map.of(
                            "employeeId", employee.getId(),
                            "provisioningTaskId", task.getId(),
                            "errorCode", task.getErrorCode() != null ? task.getErrorCode() : "DEAD"
                    )
            );
        });
    }

    @Override
    @Transactional
    public void onGrantRemovalApproved(Long grantId, ApprovalRequest approvalRequest, UserPrincipal approver) {
        AccessGrant grant = grantRepository.findByIdForUpdate(grantId)
                .orElseThrow(() -> new ResourceNotFoundException("Access grant not found"));
        Employee employee = grant.getEmployee();

        if (grant.getStatus() == AccessGrantStatus.REVOKED
                || grant.getRevocationStatus() == RevocationOperationStatus.COMPLETED) {
            throw new ConflictException("Access grant is already revoked.");
        }
        if ((grant.getRevocationStatus() == RevocationOperationStatus.QUEUED
                || grant.getRevocationStatus() == RevocationOperationStatus.EXECUTING)
                && grant.getRevocationTaskId() != null) {
            return;
        }

        RevocationInitiatorType initiatorType = grant.getRevocationInitiatorType() != null
                ? grant.getRevocationInitiatorType()
                : RevocationInitiatorType.EMPLOYEE_REQUESTED_REMOVAL;
        int attempt = grant.getRevocationAttempt() > 0 ? grant.getRevocationAttempt() : 1;
        grant.setRevocationAttempt(attempt);
        String idempotencyKey = "revoke:grant:" + grant.getId() + ":a" + attempt + ":" + initiatorType.name();

        Long taskId = createOrResolveRevocationTask(
                grant,
                employee,
                approvalRequest,
                initiatorType,
                grant.getRevocationReason(),
                idempotencyKey,
                approver != null ? approver.email() : "SYSTEM"
        );

        grant.setRevocationTaskId(taskId);
        grant.setRevocationStatus(RevocationOperationStatus.QUEUED);
        grant.setRevocationIdempotencyKey(idempotencyKey);
        AccessGrant saved = grantRepository.save(grant);

        auditService.record(
                approver != null ? approver.email() : "SYSTEM",
                "GRANT_REMOVAL_APPROVED_QUEUED",
                "ACCESS_GRANT",
                String.valueOf(saved.getId()),
                Map.of(
                        "employeeId", employee.getId(),
                        "approvalRequestId", approvalRequest.getId(),
                        "provisioningTaskId", taskId != null ? taskId : 0L
                )
        );
        if (notificationService != null && employee.getUserId() != null) {
            notificationService.notifyUser(
                    employee.getUserId(),
                    "ACCESS_REVOCATION_INITIATED",
                    "Access removal approved: " + grant.getTargetSystem(),
                    "Removal of " + grant.getTargetSystem() + " (" + grant.getEntitlementKey() + ") is queued.",
                    "ACCESS_GRANT",
                    grant.getId(),
                    "grant-revoke-approved:" + approvalRequest.getId()
            );
        }
    }

    @Override
    @Transactional
    public void onGrantRemovalRejected(Long grantId, ApprovalRequest approvalRequest, UserPrincipal approver) {
        AccessGrant grant = grantRepository.findByIdForUpdate(grantId)
                .orElseThrow(() -> new ResourceNotFoundException("Access grant not found"));
        if (grant.getRevocationStatus() == RevocationOperationStatus.REQUESTED) {
            grant.setRevocationStatus(RevocationOperationStatus.NONE);
            grant.setRevocationIdempotencyKey(null);
            grantRepository.save(grant);
        }
        auditService.record(
                approver != null ? approver.email() : "SYSTEM",
                "GRANT_REMOVAL_REJECTED",
                "ACCESS_GRANT",
                String.valueOf(grant.getId()),
                Map.of(
                        "employeeId", grant.getEmployee().getId(),
                        "approvalRequestId", approvalRequest.getId()
                )
        );
        if (notificationService != null && grant.getEmployee().getUserId() != null) {
            notificationService.notifyUser(
                    grant.getEmployee().getUserId(),
                    "ACCESS_REMOVAL_REJECTED",
                    "Access removal request rejected: " + grant.getTargetSystem(),
                    "Your removal request for " + grant.getTargetSystem() + " (" + grant.getEntitlementKey() + ") was rejected.",
                    "ACCESS_GRANT",
                    grant.getId(),
                    "grant-revoke-rejected:" + approvalRequest.getId()
            );
        }
    }

    private Long createOrResolveRevocationTask(
            AccessGrant grant,
            Employee employee,
            ApprovalRequest approvalRequest,
            RevocationInitiatorType initiatorType,
            String reason,
            String idempotencyKey,
            String actorEmail
    ) {
        if (provisioningTaskRepository == null) {
            return null;
        }
        if (provisioningTaskRepository.existsByIdempotencyKey(idempotencyKey)) {
            return grant.getRevocationTaskId();
        }
        long version = employee.getPlanVersion() != null ? employee.getPlanVersion() : 0L;
        ProvisioningTask task = new ProvisioningTask();
        task.setEmployee(employee);
        task.setApprovalRequest(approvalRequest);
        task.setTargetSystem(grant.getTargetSystem());
        task.setOperation(resolveRevokeAction(grant.getTargetSystem()));
        task.setEntitlementKey(grant.getEntitlementKey());
        task.setPlanVersion(version);
        task.setParamsJson(serializeRevocationParams(grant, initiatorType, reason));
        task.setIdempotencyKey(idempotencyKey);
        task.setStatus(ProvisioningTaskStatus.PENDING);
        task.setMaxAttempts(3);
        ProvisioningTask savedTask = provisioningTaskRepository.save(task);
        auditService.record(
                actorEmail,
                "PROVISIONING_TASK_CREATED",
                "PROVISIONING_TASK",
                String.valueOf(savedTask.getId()),
                Map.of(
                        "employeeId", employee.getId(),
                        "grantId", grant.getId(),
                        "targetSystem", grant.getTargetSystem().name(),
                        "operation", savedTask.getOperation().name(),
                        "initiatorType", initiatorType.name()
                )
        );
        return savedTask.getId();
    }

    private void revokeGrant(AccessGrant grant, Instant now, ConnectorOutcome outcome) {
        boolean wasPendingUser = grant.getStatus() == AccessGrantStatus.PENDING_USER;
        grant.setStatus(AccessGrantStatus.REVOKED);
        grant.setRevokedAt(now);
        grant.setRevocationStatus(RevocationOperationStatus.COMPLETED);
        AccessGrant saved = grantRepository.save(grant);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("employeeId", saved.getEmployee().getId());
        payload.put("targetSystem", saved.getTargetSystem().name());
        payload.put("entitlementKey", saved.getEntitlementKey());
        payload.put("simulated", outcome != null && outcome.simulated());
        payload.put("verifiedRemoteAbsence", outcome != null && outcome.verifiedRemoteAbsence());
        auditService.record(
                "SYSTEM",
                wasPendingUser ? "PENDING_USER_INVITATION_INVALIDATED" : "GRANT_REVOKED",
                "ACCESS_GRANT",
                String.valueOf(saved.getId()),
                payload
        );
    }

    @Transactional(readOnly = true)
    public List<CatalogResourceResponse> getCatalog() {
        if (policyRepository == null) {
            return List.of();
        }
        boolean simulated = connectorProperties != null && connectorProperties.isSimulatedMode();
        Map<String, CatalogResourceResponse> dedup = new LinkedHashMap<>();
        for (Policy p : policyRepository.findAllByOrderByPriorityAscIdAsc()) {
            if (!p.isEnabled() || p.getTrigger() == PolicyTrigger.LEAVER) {
                continue;
            }
            PolicyApp app;
            try {
                app = PolicyApp.valueOf(p.getTargetSystem());
            } catch (Exception ex) {
                continue;
            }
            String key = app.name() + ":" + p.getEntitlementKey();
            dedup.putIfAbsent(key, new CatalogResourceResponse(
                    key,
                    app,
                    p.getEntitlementKey(),
                    app.name() + " · " + p.getEntitlementKey(),
                    p.getName(),
                    p.isRequiresApproval(),
                    simulated
            ));
        }
        return List.copyOf(dedup.values());
    }

    @Transactional(noRollbackFor = ConflictException.class)
    public DirectGrantResponse initiateDirectGrant(DirectGrantRequest request, UserPrincipal principal) {
        if (principal == null || (principal.role() != Role.HR_ADMIN && principal.role() != Role.MANAGER)) {
            throw new ForbiddenException("Only HR_ADMIN or MANAGER can initiate direct grants.");
        }
        if (employeeRepository == null) {
            throw new IllegalStateException("EmployeeRepository is unavailable.");
        }
        Employee employee = employeeRepository.findById(request.employeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found."));
        if (employee.getAccountSecurityStatus() == AccountSecurityStatus.SUSPENDED) {
            throw new ConflictException("Cannot grant access while the employee account is suspended.");
        }

        if (principal.role() == Role.MANAGER) {
            Long managerId = employee.getManager() != null ? employee.getManager().getId() : null;
            boolean allowed = accessControlService != null
                    ? accessControlService.canAccessEmployee(principal, managerId)
                    : (managerId != null && managerId.equals(principal.id()));
            if (!allowed) {
                throw new ForbiddenException("You are not authorized to grant access for this employee.");
            }
        }

        String entitlement = request.entitlementKey().trim();
        String reason = request.reason().trim();
        if (entitlement.isEmpty() || reason.isEmpty()) {
            throw new BadRequestException("Entitlement key and business justification are required.");
        }

        boolean hasActiveOrPendingGrant = grantRepository
                .findFirstByEmployeeIdAndTargetSystemAndEntitlementKeyAndStatusIn(
                        employee.getId(),
                        request.targetSystem(),
                        entitlement,
                        List.of(AccessGrantStatus.ACTIVE, AccessGrantStatus.PENDING_USER)
                )
                .isPresent();
        if (hasActiveOrPendingGrant) {
            throw new ConflictException("Employee already has an active or pending grant for this entitlement.");
        }

        if (provisioningTaskRepository != null) {
            boolean hasPendingTask = provisioningTaskRepository
                    .findAllByEmployeeIdAndStatusIn(
                            employee.getId(),
                            List.of(
                                    ProvisioningTaskStatus.PENDING,
                                    ProvisioningTaskStatus.RUNNING,
                                    ProvisioningTaskStatus.FAILED_RETRYING
                            )
                    )
                    .stream()
                    .anyMatch(t -> t.getTargetSystem() == request.targetSystem()
                            && t.getEntitlementKey().equalsIgnoreCase(entitlement)
                            && (t.getOperation() == PolicyActionType.ADD_TO_TEAM
                            || t.getOperation() == PolicyActionType.ASSIGN_ROLE
                            || t.getOperation() == PolicyActionType.SEND_EMAIL));
            if (hasPendingTask) {
                throw new ConflictException("Provisioning task is already queued for this entitlement.");
            }
        }

        if (approvalRequestRepository != null) {
            boolean hasPendingApproval = approvalRequestRepository
                    .findAllByEmployeeIdAndStatus(employee.getId(), ApprovalStatus.PENDING)
                    .stream()
                    .anyMatch(a -> a.getTargetGrantId() == null
                            && a.getPlanJson() != null
                            && a.getPlanJson().contains(request.targetSystem().name())
                            && a.getPlanJson().contains(entitlement));
            if (hasPendingApproval) {
                throw new ConflictException("An approval request is already pending for this entitlement.");
            }
        }

        PolicySimulationResponse moverEval = evaluatePolicyForDirectGrant(employee, PolicyTrigger.MOVER);
        boolean requiresApproval = moverEval != null && moverEval.requiresApproval();
        PolicySimulationResponse grantPlan = buildDirectGrantPlan(request.targetSystem(), entitlement);

        if (requiresApproval && approvalRequestRepository != null && userRepository != null) {
            Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
            User requester = userRepository.findById(principal.id()).orElse(null);
            ApprovalRequest req = new ApprovalRequest();
            req.setEmployee(employee);
            req.setRequestedByUser(requester);
            req.setApproverUser(employee.getManager());
            req.setLifecycleAction(PolicyTrigger.MOVER);
            req.setStatus(ApprovalStatus.PENDING);
            req.setPlanVersion(employee.getPlanVersion() != null ? employee.getPlanVersion() : 0L);
            req.setPlanJson(serializePlanSafe(grantPlan));
            req.setDecisionReason(reason);
            req.setExpiresAt(now.plus(7, ChronoUnit.DAYS));
            ApprovalRequest savedApproval = approvalRequestRepository.save(req);

            auditService.record(
                    principal.email(),
                    "DIRECT_GRANT_APPROVAL_REQUESTED",
                    "ApprovalRequest",
                    String.valueOf(savedApproval.getId()),
                    Map.of(
                            "employeeId", employee.getId(),
                            "targetSystem", request.targetSystem().name(),
                            "entitlementKey", entitlement,
                            "initiatorRole", principal.role().name()
                    )
            );
            if (notificationService != null && employee.getManager() != null) {
                notificationService.notifyUser(
                        employee.getManager().getId(),
                        "APPROVAL_REQUESTED",
                        "Direct access grant awaiting approval",
                        principal.name() + " requested " + request.targetSystem() + " (" + entitlement + ") for " + employee.getName(),
                        "APPROVAL",
                        savedApproval.getId(),
                        "direct-grant-approval:" + savedApproval.getId()
                );
            }
            ApprovalResponse approvalDto = new ApprovalResponse(
                    savedApproval.getId(),
                    employee.getId(),
                    employee.getName(),
                    employee.getEmail(),
                    savedApproval.getLifecycleAction(),
                    savedApproval.getStatus(),
                    savedApproval.getPlanVersion(),
                    grantPlan,
                    principal.name(),
                    employee.getManager() != null ? employee.getManager().getName() : null,
                    savedApproval.getDecisionReason(),
                    savedApproval.getExpiresAt(),
                    savedApproval.getDecidedAt(),
                    savedApproval.getCreatedAt()
            );
            return new DirectGrantResponse(
                    employee.getId(),
                    request.targetSystem(),
                    entitlement,
                    true,
                    "PENDING_APPROVAL",
                    savedApproval.getId(),
                    null,
                    approvalDto
            );
        }

        if (provisioningTaskRepository == null) {
            throw new IllegalStateException("ProvisioningTaskRepository is unavailable.");
        }
        long version = employee.getPlanVersion() != null ? employee.getPlanVersion() : 0L;
        long existingCount = grantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(employee.getId()).size();
        String idempotencyKey = "direct:emp:" + employee.getId()
                + ":" + request.targetSystem().name()
                + ":" + entitlement
                + ":v" + version
                + ":n" + existingCount;

        ProvisioningTask task = new ProvisioningTask();
        task.setEmployee(employee);
        task.setTargetSystem(request.targetSystem());
        task.setOperation(resolveGrantAction(request.targetSystem()));
        task.setEntitlementKey(entitlement);
        task.setPlanVersion(version);
        task.setParamsJson(serializeDirectGrantParams(entitlement, principal, reason));
        task.setIdempotencyKey(idempotencyKey.length() <= 128 ? idempotencyKey : idempotencyKey.substring(0, 128));
        task.setStatus(ProvisioningTaskStatus.PENDING);
        task.setMaxAttempts(3);
        ProvisioningTask savedTask = provisioningTaskRepository.save(task);

        auditService.record(
                principal.email(),
                "DIRECT_GRANT_QUEUED",
                "PROVISIONING_TASK",
                String.valueOf(savedTask.getId()),
                Map.of(
                        "employeeId", employee.getId(),
                        "targetSystem", request.targetSystem().name(),
                        "entitlementKey", entitlement,
                        "initiatorRole", principal.role().name(),
                        "reason", reason
                )
        );
        if (notificationService != null && employee.getUserId() != null) {
            notificationService.notifyUser(
                    employee.getUserId(),
                    "ACCESS_GRANT_QUEUED",
                    "Access grant queued: " + request.targetSystem(),
                    principal.name() + " granted " + request.targetSystem() + " (" + entitlement + "). Provisioning is queued.",
                    "ACCESS_GRANT",
                    savedTask.getId(),
                    "direct-grant-task:" + savedTask.getId()
            );
        }

        return new DirectGrantResponse(
                employee.getId(),
                request.targetSystem(),
                entitlement,
                false,
                "QUEUED",
                null,
                savedTask.getId(),
                null
        );
    }

    private PolicySimulationResponse evaluatePolicyForDirectGrant(Employee employee, PolicyTrigger trigger) {
        if (policyEvaluationService == null || policyRepository == null) {
            return null;
        }
        PolicySimulationRequest.Subject subject = new PolicySimulationRequest.Subject(
                employee.getDepartment(),
                employee.getJobRole(),
                employee.getEmploymentType(),
                employee.getLocation()
        );
        return policyEvaluationService.evaluate(trigger, subject, policyRepository.findAllByOrderByPriorityAscIdAsc());
    }

    private PolicyActionType resolveGrantAction(PolicyApp targetSystem) {
        return switch (targetSystem) {
            case GITHUB, SLACK -> PolicyActionType.ADD_TO_TEAM;
            case DISCORD -> PolicyActionType.ASSIGN_ROLE;
            case EMAIL -> PolicyActionType.SEND_EMAIL;
        };
    }

    private PolicySimulationResponse buildDirectGrantPlan(PolicyApp targetSystem, String entitlement) {
        PolicySimulationResponse.SimulatedAction action = new PolicySimulationResponse.SimulatedAction(
                targetSystem,
                resolveGrantAction(targetSystem),
                Map.of(resolveParamKey(targetSystem), entitlement),
                List.of()
        );
        return new PolicySimulationResponse(List.of(), List.of(), List.of(action), true, null, List.of());
    }

    private String serializePlanSafe(PolicySimulationResponse plan) {
        if (objectMapper == null) return "{}";
        try {
            return objectMapper.writeValueAsString(plan);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    private String serializeDirectGrantParams(String entitlement, UserPrincipal principal, String reason) {
        if (objectMapper == null) return "{}";
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "entitlement", entitlement,
                    "initiator", principal.email(),
                    "reason", reason
            ));
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    @Transactional(noRollbackFor = ConflictException.class)
    public AccessGrantResponse initiateGrantRevocation(
            Long grantId,
            RevocationInitiatorType initiatorType,
            UserPrincipal principal,
            String rawReason
    ) {
        if (principal == null) {
            throw new ForbiddenException("Authentication required");
        }
        AccessGrant grant = grantRepository.findByIdForUpdate(grantId)
                .orElseThrow(() -> new ResourceNotFoundException("Access grant not found"));
        Employee employee = grant.getEmployee();

        enforceRevocationAuthorization(initiatorType, principal, employee);

        if (grant.getRevocationStatus() == RevocationOperationStatus.REQUESTED
                || grant.getRevocationStatus() == RevocationOperationStatus.QUEUED
                || grant.getRevocationStatus() == RevocationOperationStatus.EXECUTING) {
            auditService.record(
                    principal.email(),
                    "ACCESS_REVOCATION_DUPLICATE_IGNORED",
                    "ACCESS_GRANT",
                    String.valueOf(grant.getId()),
                    Map.of(
                            "employeeId", employee.getId(),
                            "revocationStatus", grant.getRevocationStatus().name(),
                            "initiatorType", initiatorType.name()
                    )
            );
            return AccessGrantResponse.from(grant);
        }

        if (grant.getStatus() == AccessGrantStatus.REVOKED
                || grant.getRevocationStatus() == RevocationOperationStatus.COMPLETED) {
            throw new ConflictException("Access grant is already revoked.");
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        String reason = rawReason != null && !rawReason.isBlank() ? rawReason.trim() : null;
        PolicySimulationResponse policyEval = evaluateRemovalPolicy(employee);
        boolean requiresApproval = initiatorType == RevocationInitiatorType.EMPLOYEE_REQUESTED_REMOVAL
                && policyEval != null
                && policyEval.requiresApproval();

        int nextAttempt = grant.getRevocationAttempt() + 1;
        grant.setRevocationAttempt(nextAttempt);
        grant.setRevocationInitiatorType(initiatorType);
        grant.setRevocationRequestedByUserId(principal.id());
        grant.setRevocationReason(reason);
        grant.setRevocationRequestedAt(now);

        if (requiresApproval && approvalRequestRepository != null && userRepository != null) {
            User requester = userRepository.findById(principal.id()).orElse(null);
            ApprovalRequest removalApproval = new ApprovalRequest();
            removalApproval.setEmployee(employee);
            removalApproval.setRequestedByUser(requester);
            removalApproval.setApproverUser(employee.getManager());
            removalApproval.setLifecycleAction(PolicyTrigger.LEAVER);
            removalApproval.setTargetGrantId(grant.getId());
            removalApproval.setStatus(ApprovalStatus.PENDING);
            removalApproval.setPlanVersion(employee.getPlanVersion() != null ? employee.getPlanVersion() : 0L);
            removalApproval.setPlanJson(serializeRevocationPlan(grant));
            removalApproval.setDecisionReason(reason != null ? reason : "Employee requested access removal");
            removalApproval.setExpiresAt(now.plus(7, ChronoUnit.DAYS));
            ApprovalRequest savedApproval = approvalRequestRepository.save(removalApproval);

            grant.setRevocationStatus(RevocationOperationStatus.REQUESTED);
            grant.setRevocationIdempotencyKey("revoke:approval:" + savedApproval.getId() + ":a" + nextAttempt);
            AccessGrant savedGrant = grantRepository.save(grant);

            auditService.record(
                    principal.email(),
                    "EMPLOYEE_ACCESS_REMOVAL_REQUESTED",
                    "ACCESS_GRANT",
                    String.valueOf(savedGrant.getId()),
                    Map.of(
                            "employeeId", employee.getId(),
                            "approvalRequestId", savedApproval.getId(),
                            "initiatorType", initiatorType.name(),
                            "revocationAttempt", nextAttempt,
                            "policyDecision", "APPROVAL_REQUIRED"
                    )
            );
            sendRevocationNotifications(savedGrant, employee, initiatorType, principal, "approval:" + savedApproval.getId());
            return AccessGrantResponse.from(savedGrant);
        }

        String idempotencyKey = "revoke:grant:" + grant.getId() + ":a" + nextAttempt + ":" + initiatorType.name();
        Long taskId = createOrResolveRevocationTask(
                grant,
                employee,
                null,
                initiatorType,
                reason,
                idempotencyKey,
                principal.email()
        );

        grant.setRevocationTaskId(taskId);
        grant.setRevocationStatus(RevocationOperationStatus.QUEUED);
        grant.setRevocationIdempotencyKey(idempotencyKey);
        AccessGrant saved = grantRepository.save(grant);

        String auditAction = switch (initiatorType) {
            case EMPLOYEE_REQUESTED_REMOVAL -> "EMPLOYEE_ACCESS_REMOVAL_QUEUED";
            case MANAGER_INITIATED_REVOCATION -> "MANAGER_ACCESS_REVOCATION_QUEUED";
            case HR_ADMIN_INITIATED_REVOCATION -> "HR_ADMIN_ACCESS_REVOCATION_QUEUED";
            case SYSTEM_INITIATED_REVOCATION -> "SYSTEM_ACCESS_REVOCATION_QUEUED";
        };
        Map<String, Object> auditPayload = new LinkedHashMap<>();
        auditPayload.put("employeeId", employee.getId());
        auditPayload.put("targetSystem", grant.getTargetSystem().name());
        auditPayload.put("entitlementKey", grant.getEntitlementKey());
        auditPayload.put("initiatorType", initiatorType.name());
        auditPayload.put("policyDecision", "DIRECT_AUTHORIZED_REVOCATION");
        if (taskId != null) {
            auditPayload.put("provisioningTaskId", taskId);
        }
        if (reason != null) {
            auditPayload.put("reason", reason);
        }
        auditService.record(principal.email(), auditAction, "ACCESS_GRANT", String.valueOf(saved.getId()), auditPayload);

        sendRevocationNotifications(saved, employee, initiatorType, principal, idempotencyKey);
        scheduleImmediateDispatchAfterCommit();
        return AccessGrantResponse.from(saved);
    }

    private void scheduleImmediateDispatchAfterCommit() {
        if (!immediateDispatchEnabled) {
            return;
        }
        ProvisioningService ps = provisioningServiceProvider != null
                ? provisioningServiceProvider.getIfAvailable()
                : null;
        if (ps == null) {
            return;
        }
        Runnable dispatch = () -> CompletableFuture.runAsync(() -> {
            try {
                ps.runDueTasks(10, "immediate-dispatch");
            } catch (Exception ignored) {
                // Durable outbox task remains queued for the background worker
            }
        });
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatch.run();
                }
            });
        } else {
            dispatch.run();
        }
    }

    private void enforceRevocationAuthorization(
            RevocationInitiatorType initiatorType,
            UserPrincipal principal,
            Employee employee
    ) {
        if (initiatorType == RevocationInitiatorType.EMPLOYEE_REQUESTED_REMOVAL) {
            if (principal.role() != Role.EMPLOYEE
                    || employee.getUserId() == null
                    || !employee.getUserId().equals(principal.id())) {
                throw new ForbiddenException("You can only remove your own access grants.");
            }
            return;
        }
        if (initiatorType == RevocationInitiatorType.MANAGER_INITIATED_REVOCATION) {
            Long managerId = employee.getManager() != null ? employee.getManager().getId() : null;
            boolean allowed = accessControlService != null
                    ? accessControlService.canAccessEmployee(principal, managerId)
                    : (principal.role() == Role.MANAGER && managerId != null && managerId.equals(principal.id()));
            if (principal.role() != Role.MANAGER || !allowed) {
                throw new ForbiddenException("You are not authorized to revoke access for this employee.");
            }
            return;
        }
        if (initiatorType == RevocationInitiatorType.HR_ADMIN_INITIATED_REVOCATION && principal.role() != Role.HR_ADMIN) {
            throw new ForbiddenException("Only HR_ADMIN can initiate organization-wide revocation.");
        }
    }

    private PolicySimulationResponse evaluateRemovalPolicy(Employee employee) {
        if (policyEvaluationService == null || policyRepository == null) {
            return null;
        }
        PolicySimulationRequest.Subject subject = new PolicySimulationRequest.Subject(
                employee.getDepartment(),
                employee.getJobRole(),
                employee.getEmploymentType(),
                employee.getLocation()
        );
        return policyEvaluationService.evaluate(
                PolicyTrigger.LEAVER,
                subject,
                policyRepository.findAllByOrderByPriorityAscIdAsc()
        );
    }

    private PolicyActionType resolveRevokeAction(PolicyApp targetSystem) {
        return switch (targetSystem) {
            case GITHUB, SLACK -> PolicyActionType.REMOVE_FROM_TEAM;
            case DISCORD -> PolicyActionType.REMOVE_ROLE;
            case EMAIL -> PolicyActionType.NOTIFY;
        };
    }

    private String serializeRevocationParams(
            AccessGrant grant,
            RevocationInitiatorType initiatorType,
            String reason
    ) {
        if (objectMapper == null) {
            return "{}";
        }
        try {
            Map<String, Object> params = new LinkedHashMap<>();
            params.put("grantId", grant.getId());
            params.put("entitlementKey", grant.getEntitlementKey());
            params.put("initiatorType", initiatorType.name());
            if (reason != null) {
                params.put("reason", reason);
            }
            return objectMapper.writeValueAsString(params);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    private String resolveParamKey(PolicyApp targetSystem) {
        return switch (targetSystem) {
            case GITHUB -> "team";
            case DISCORD -> "role";
            case SLACK -> "channel";
            case EMAIL -> "entitlement";
        };
    }

    private String serializeRevocationPlan(AccessGrant grant) {
        if (objectMapper == null) {
            return "{}";
        }
        PolicySimulationResponse.SimulatedAction action = new PolicySimulationResponse.SimulatedAction(
                grant.getTargetSystem(),
                resolveRevokeAction(grant.getTargetSystem()),
                Map.of(resolveParamKey(grant.getTargetSystem()), grant.getEntitlementKey()),
                List.of()
        );
        try {
            return objectMapper.writeValueAsString(new PolicySimulationResponse(
                    List.of(),
                    List.of(),
                    List.of(action),
                    true,
                    null,
                    List.of()
            ));
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    private void sendRevocationNotifications(
            AccessGrant grant,
            Employee employee,
            RevocationInitiatorType initiatorType,
            UserPrincipal principal,
            String dedupeSuffix
    ) {
        if (notificationService == null) {
            return;
        }
        String dedupeKey = "grant-revoke:" + grant.getId() + ":" + dedupeSuffix;
        if (initiatorType == RevocationInitiatorType.EMPLOYEE_REQUESTED_REMOVAL) {
            String title = "Access removal requested by " + employee.getName();
            String msg = employee.getName() + " requested removal of " + grant.getTargetSystem()
                    + " (" + grant.getEntitlementKey() + "). Status: " + grant.getRevocationStatus() + ".";
            if (employee.getManager() != null) {
                notificationService.notifyUser(
                        employee.getManager().getId(),
                        "ACCESS_REMOVAL_REQUESTED",
                        title,
                        msg,
                        "ACCESS_GRANT",
                        grant.getId(),
                        dedupeKey
                );
            }
            notificationService.notifyHrAdmins(
                    "ACCESS_REMOVAL_REQUESTED",
                    title,
                    msg,
                    "ACCESS_GRANT",
                    grant.getId(),
                    dedupeKey
            );
        } else if (employee.getUserId() != null) {
            String actorLabel = initiatorType == RevocationInitiatorType.HR_ADMIN_INITIATED_REVOCATION
                    ? "HR Admin (" + principal.name() + ")"
                    : "Manager (" + principal.name() + ")";
            notificationService.notifyUser(
                    employee.getUserId(),
                    "ACCESS_REVOCATION_INITIATED",
                    "Access removal initiated: " + grant.getTargetSystem(),
                    actorLabel + " initiated removal of " + grant.getTargetSystem()
                            + " (" + grant.getEntitlementKey() + "). Status: " + grant.getRevocationStatus() + ".",
                    "ACCESS_GRANT",
                    grant.getId(),
                    dedupeKey
            );
        }
    }

    @Transactional(readOnly = true)
    public List<AccessGrantResponse> listGrants(Long employeeId, AccessGrantStatus status, UserPrincipal principal) {
        List<AccessGrant> rows;
        if (principal.role() == Role.HR_ADMIN) {
            if (employeeId != null) {
                rows = grantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(employeeId);
            } else if (status != null) {
                rows = grantRepository.findAllByStatusOrderByGrantedAtDesc(status);
            } else {
                rows = grantRepository.findAllByOrderByGrantedAtDesc();
            }
        } else {
            rows = grantRepository.findByEmployeeManagerIdOrderByGrantedAtDesc(principal.id());
            if (employeeId != null) {
                rows = rows.stream().filter(g -> g.getEmployee().getId().equals(employeeId)).toList();
            }
            if (status != null) {
                rows = rows.stream().filter(g -> g.getStatus() == status).toList();
            }
        }
        return rows.stream().map(AccessGrantResponse::from).toList();
    }
}
