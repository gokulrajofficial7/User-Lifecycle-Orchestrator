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
import com.ulo.notifications.NotificationService;
import com.ulo.policies.PolicyEvaluationService;
import com.ulo.policies.PolicyRepository;
import com.ulo.policies.PolicySimulationRequest;
import com.ulo.policies.PolicySimulationResponse;
import com.ulo.policies.PolicyTrigger;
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
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ApprovalService {

    private static final long APPROVAL_TTL_HOURS = 72L;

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

        validateTriggerTransition(employee.getStatus(), trigger);

        // Cancel any superseded PENDING approvals for this employee
        List<ApprovalRequest> existingPending = approvalRequestRepository.findAllByEmployeeIdAndStatus(
                employeeId, ApprovalStatus.PENDING
        );
        for (ApprovalRequest stale : existingPending) {
            stale.setStatus(ApprovalStatus.CANCELLED);
            stale.setDecidedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
            stale.setDecisionReason("Superseded by new " + trigger + " lifecycle trigger");
            approvalRequestRepository.save(stale);
        }

        PolicySimulationRequest.Subject subject = new PolicySimulationRequest.Subject(
                employee.getDepartment(),
                employee.getJobRole(),
                employee.getEmploymentType(),
                employee.getLocation()
        );
        PolicySimulationResponse plan = policyEvaluationService.evaluate(
                trigger, subject, policyRepository.findAllByOrderByPriorityAscIdAsc()
        );

        long nextPlanVersion = (employee.getPlanVersion() != null ? employee.getPlanVersion() : 0L) + 1L;
        employee.setPlanVersion(nextPlanVersion);

        if (plan.requiresApproval()) {
            User requester = userRepository.findById(principal.id()).orElse(null);
            ApprovalRequest req = new ApprovalRequest();
            req.setEmployee(employee);
            req.setRequestedByUser(requester);
            req.setLifecycleAction(trigger);
            req.setStatus(ApprovalStatus.PENDING);
            req.setPlanVersion(nextPlanVersion);
            req.setPlanJson(serializePlan(plan));
            req.setNonce(UUID.randomUUID().toString());
            req.setTokenHash(sha256Hex(UUID.randomUUID().toString() + ":" + req.getNonce()));
            req.setExpiresAt(Instant.now().plus(APPROVAL_TTL_HOURS, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MICROS));

            employee.setStatus(EmployeeStatus.PENDING_APPROVAL);
            employeeRepository.save(employee);
            ApprovalRequest savedReq = approvalRequestRepository.save(req);

            auditService.record(
                    principal.email(),
                    "APPROVAL_REQUESTED",
                    "APPROVAL_REQUEST",
                    String.valueOf(savedReq.getId()),
                    Map.of(
                            "employeeId", employee.getId(),
                            "trigger", trigger.name(),
                            "planVersion", nextPlanVersion,
                            "actionCount", plan.actions().size()
                    )
            );

            if (notificationService != null && employee.getManager() != null) {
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

        employee.setStatus(trigger == PolicyTrigger.LEAVER ? EmployeeStatus.AUTO_REVOKING : EmployeeStatus.PROVISIONING);
        employeeRepository.save(employee);

        int tasksCreated = dispatchIfAvailable(employee, plan, null, principal.email());

        auditService.record(
                principal.email(),
                "LIFECYCLE_TRIGGERED",
                "EMPLOYEE",
                String.valueOf(employee.getId()),
                Map.of(
                        "trigger", trigger.name(),
                        "planVersion", nextPlanVersion,
                        "requiresApproval", false,
                        "tasksCreated", tasksCreated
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
        if (req.getStatus() != ApprovalStatus.PENDING) {
            throw new ConflictException("Only PENDING approval requests can be cancelled");
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        User actor = userRepository.findById(principal.id()).orElse(null);

        req.setStatus(ApprovalStatus.CANCELLED);
        req.setApproverUser(actor);
        req.setDecidedAt(now);
        req.setDecisionReason(decision != null ? trimToNull(decision.reason()) : null);
        approvalRequestRepository.save(req);

        Employee employee = req.getEmployee();
        if (employee.getStatus() == EmployeeStatus.PENDING_APPROVAL) {
            employee.setStatus(EmployeeStatus.DRAFT);
            employeeRepository.save(employee);
        }

        auditService.record(
                principal.email(),
                "APPROVAL_CANCELLED",
                "APPROVAL_REQUEST",
                String.valueOf(req.getId()),
                Map.of("approvalId", req.getId(), "employeeId", employee.getId())
        );

        return toResponse(req);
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
                req.getCreatedAt()
        );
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

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
