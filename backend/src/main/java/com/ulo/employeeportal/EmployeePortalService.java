package com.ulo.employeeportal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.approvals.ApprovalRequest;
import com.ulo.approvals.ApprovalRequestRepository;
import com.ulo.approvals.ApprovalResponse;
import com.ulo.approvals.ApprovalStatus;
import com.ulo.audit.AuditService;
import com.ulo.common.exception.BadRequestException;
import com.ulo.common.exception.ConflictException;
import com.ulo.common.exception.ForbiddenException;
import com.ulo.common.exception.ResourceNotFoundException;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeResponse;
import com.ulo.employees.EmployeeStatus;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantResponse;
import com.ulo.grants.AccessGrantService;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.grants.CatalogResourceResponse;
import com.ulo.grants.RevocationInitiatorType;
import com.ulo.grants.RevokeGrantRequest;
import com.ulo.notifications.NotificationRepository;
import com.ulo.notifications.NotificationService;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.policies.PolicySimulationResponse;
import com.ulo.policies.PolicyTrigger;
import com.ulo.provisioning.ProvisioningTask;
import com.ulo.provisioning.ProvisioningTaskRepository;
import com.ulo.provisioning.ProvisioningTaskStatus;
import com.ulo.auth.UserPrincipal;
import com.ulo.users.AccountSecurityStatus;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Service
public class EmployeePortalService {

    private final EmployeeRepository employeeRepository;
    private final AccessGrantRepository accessGrantRepository;
    private final ApprovalRequestRepository approvalRequestRepository;
    private final ProvisioningTaskRepository provisioningTaskRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationService notificationService;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final AccessGrantService accessGrantService;

    public EmployeePortalService(
            EmployeeRepository employeeRepository,
            AccessGrantRepository accessGrantRepository,
            ApprovalRequestRepository approvalRequestRepository,
            ProvisioningTaskRepository provisioningTaskRepository,
            NotificationRepository notificationRepository,
            NotificationService notificationService,
            UserRepository userRepository,
            AuditService auditService,
            ObjectMapper objectMapper,
            AccessGrantService accessGrantService
    ) {
        this.employeeRepository = employeeRepository;
        this.accessGrantRepository = accessGrantRepository;
        this.approvalRequestRepository = approvalRequestRepository;
        this.provisioningTaskRepository = provisioningTaskRepository;
        this.notificationRepository = notificationRepository;
        this.notificationService = notificationService;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.accessGrantService = accessGrantService;
    }

    @Transactional(readOnly = true)
    public EmployeeResponse getProfile(UserPrincipal principal) {
        return EmployeeResponse.from(resolveEmployee(principal));
    }

    @Transactional(readOnly = true)
    public EmployeePortalDashboardResponse getDashboard(UserPrincipal principal) {
        Employee employee = resolveEmployee(principal);
        List<AccessGrantResponse> grants = accessGrantRepository
                .findAllByEmployeeIdOrderByGrantedAtDesc(employee.getId())
                .stream()
                .map(AccessGrantResponse::from)
                .toList();
        List<ApprovalResponse> requests = approvalRequestRepository
                .findAllByEmployeeIdOrderByCreatedAtDesc(employee.getId())
                .stream()
                .map(this::toApprovalResponse)
                .toList();
        List<EmployeeActivityItemResponse> activity = buildActivity(employee.getId());

        int activeGrantsCount = (int) grants.stream()
                .filter(g -> g.status() == AccessGrantStatus.ACTIVE)
                .count();
        int pendingRequestsCount = (int) requests.stream()
                .filter(r -> r.status() == ApprovalStatus.PENDING)
                .count();
        long unreadNotifications = notificationRepository.countByRecipientUserIdAndReadFalse(principal.id());

        return new EmployeePortalDashboardResponse(
                EmployeeResponse.from(employee),
                activeGrantsCount,
                pendingRequestsCount,
                unreadNotifications,
                grants.stream().limit(5).toList(),
                requests.stream().limit(5).toList(),
                activity.stream().limit(8).toList()
        );
    }

    @Transactional(readOnly = true)
    public List<CatalogResourceResponse> getCatalog() {
        return accessGrantService.getCatalog();
    }

    @Transactional(readOnly = true)
    public List<AccessGrantResponse> getAccessGrants(UserPrincipal principal) {
        Employee employee = resolveEmployee(principal);
        return accessGrantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(employee.getId())
                .stream()
                .map(AccessGrantResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ApprovalResponse> getAccessRequests(UserPrincipal principal) {
        Employee employee = resolveEmployee(principal);
        return approvalRequestRepository.findAllByEmployeeIdOrderByCreatedAtDesc(employee.getId())
                .stream()
                .map(this::toApprovalResponse)
                .toList();
    }

    @Transactional
    public ApprovalResponse submitAccessRequest(UserPrincipal principal, EmployeeAccessRequestPayload payload) {
        Employee employee = resolveEmployee(principal);
        if (employee.getAccountSecurityStatus() == AccountSecurityStatus.SUSPENDED) {
            throw new ConflictException("Suspended accounts cannot submit access requests.");
        }
        User requester = userRepository.findById(principal.id())
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));

        String entitlement = payload.entitlementKey().trim();
        String reason = payload.reason().trim();
        if (entitlement.isEmpty() || reason.isEmpty()) {
            throw new BadRequestException("Entitlement key and justification reason are required.");
        }

        PolicySimulationResponse plan = buildPlanForRequest(payload.targetSystem(), entitlement);

        ApprovalRequest request = new ApprovalRequest();
        request.setEmployee(employee);
        request.setRequestedByUser(requester);
        request.setApproverUser(employee.getManager());
        request.setLifecycleAction(PolicyTrigger.MOVER);
        request.setStatus(ApprovalStatus.PENDING);
        request.setPlanVersion(employee.getPlanVersion() != null ? employee.getPlanVersion() : 0L);
        request.setPlanJson(serializePlan(plan));
        request.setDecisionReason(reason);
        request.setExpiresAt(Instant.now().plus(48, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MICROS));

        ApprovalRequest saved = approvalRequestRepository.save(request);

        String title = "Access request from " + employee.getName();
        String msg = employee.getName() + " requested " + payload.targetSystem() + " (" + entitlement + "): " + reason;
        String dedupeKey = "emp-access-req:" + saved.getId();

        if (employee.getManager() != null) {
            notificationService.notifyUser(
                    employee.getManager().getId(),
                    "APPROVAL_REQUESTED",
                    title,
                    msg,
                    "APPROVAL_REQUEST",
                    saved.getId(),
                    dedupeKey
            );
        }
        notificationService.notifyHrAdmins(
                "APPROVAL_REQUESTED",
                title,
                msg,
                "APPROVAL_REQUEST",
                saved.getId(),
                dedupeKey
        );

        auditService.record(
                principal.email(),
                "EMPLOYEE_ACCESS_REQUEST_SUBMITTED",
                "ApprovalRequest",
                String.valueOf(saved.getId()),
                Map.of(
                        "employeeId", employee.getId(),
                        "targetSystem", payload.targetSystem().name(),
                        "entitlementKey", entitlement
                )
        );

        return toApprovalResponse(saved);
    }

    @Transactional(noRollbackFor = ConflictException.class)
    public ApprovalResponse withdrawRequest(UserPrincipal principal, Long requestId) {
        Employee employee = resolveEmployee(principal);
        ApprovalRequest req = approvalRequestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Access request not found."));
        if (!req.getEmployee().getId().equals(employee.getId())) {
            throw new ForbiddenException("You can only withdraw your own access requests.");
        }
        if (req.getStatus() == ApprovalStatus.WITHDRAWN) {
            return toApprovalResponse(req);
        }
        if (req.getStatus() != ApprovalStatus.PENDING) {
            throw new ConflictException("Only pending access requests can be withdrawn.");
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        req.setStatus(ApprovalStatus.WITHDRAWN);
        req.setDecidedAt(now);
        req.setDecisionReason("Withdrawn by employee");
        ApprovalRequest saved = approvalRequestRepository.save(req);

        cancelEligibleTasksForApproval(saved.getId(), "EMPLOYEE_WITHDRAWN", "Withdrawn by employee", principal.email());

        auditService.record(
                principal.email(),
                "EMPLOYEE_REQUEST_WITHDRAWN",
                "ApprovalRequest",
                String.valueOf(saved.getId()),
                Map.of("employeeId", employee.getId(), "status", saved.getStatus().name())
        );
        notifyApproversOfEmployeeAction(
                employee,
                saved.getId(),
                "ACCESS_REQUEST_WITHDRAWN",
                "Access request withdrawn by " + employee.getName(),
                employee.getName() + " withdrew pending request #" + saved.getId() + ".",
                "emp-withdraw:" + saved.getId()
        );
        return toApprovalResponse(saved);
    }

    @Transactional(noRollbackFor = ConflictException.class)
    public ApprovalResponse declineApprovedRequest(UserPrincipal principal, Long requestId) {
        Employee employee = resolveEmployee(principal);
        ApprovalRequest req = approvalRequestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Access request not found."));
        if (!req.getEmployee().getId().equals(employee.getId())) {
            throw new ForbiddenException("You can only decline your own access requests.");
        }
        if (req.getStatus() == ApprovalStatus.DECLINED) {
            return toApprovalResponse(req);
        }
        if (req.getStatus() != ApprovalStatus.APPROVED) {
            throw new ConflictException("Only approved access requests awaiting provisioning can be declined.");
        }

        List<ProvisioningTask> tasks = provisioningTaskRepository.findAllByApprovalRequestIdForUpdate(req.getId());
        for (ProvisioningTask task : tasks) {
            if (task.getStatus() == ProvisioningTaskStatus.RUNNING) {
                throw new ConflictException("Cannot decline while provisioning is currently running.");
            }
            if (task.getStatus() == ProvisioningTaskStatus.DONE) {
                boolean activeGrantExists = accessGrantRepository
                        .findFirstByEmployeeIdAndTargetSystemAndEntitlementKeyAndStatusIn(
                                employee.getId(),
                                task.getTargetSystem(),
                                task.getEntitlementKey(),
                                List.of(AccessGrantStatus.ACTIVE)
                        )
                        .isPresent();
                if (activeGrantExists) {
                    throw new ConflictException("Access is already active. Use access removal instead.");
                }
            }
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        for (ProvisioningTask task : tasks) {
            if (task.getStatus() == ProvisioningTaskStatus.PENDING
                    || task.getStatus() == ProvisioningTaskStatus.FAILED_RETRYING
                    || task.getStatus() == ProvisioningTaskStatus.DEAD) {
                task.setStatus(ProvisioningTaskStatus.CANCELLED);
                task.setLockedUntil(null);
                task.setErrorCode("EMPLOYEE_DECLINED");
                task.setErrorMessage("Declined by employee before provisioning completed.");
                provisioningTaskRepository.save(task);
                auditService.record(
                        principal.email(),
                        "PROVISIONING_TASK_CANCELLED",
                        "PROVISIONING_TASK",
                        String.valueOf(task.getId()),
                        Map.of("reason", "employee_declined", "approvalRequestId", req.getId())
                );
            }
            accessGrantRepository
                    .findFirstByEmployeeIdAndTargetSystemAndEntitlementKeyAndStatusIn(
                            employee.getId(),
                            task.getTargetSystem(),
                            task.getEntitlementKey(),
                            List.of(AccessGrantStatus.PENDING_USER)
                    )
                    .ifPresent(pendingGrant -> accessGrantService.initiateGrantRevocation(
                            pendingGrant.getId(),
                            RevocationInitiatorType.EMPLOYEE_REQUESTED_REMOVAL,
                            principal,
                            "Declined pending invitation before completion"
                    ));
        }

        req.setStatus(ApprovalStatus.DECLINED);
        req.setDecidedAt(now);
        req.setDecisionReason("Declined by employee before provisioning");
        ApprovalRequest saved = approvalRequestRepository.save(req);

        recomputeEmployeeStatusIfNoActiveWork(employee);

        auditService.record(
                principal.email(),
                "EMPLOYEE_ACCESS_DECLINED",
                "ApprovalRequest",
                String.valueOf(saved.getId()),
                Map.of("employeeId", employee.getId(), "status", saved.getStatus().name())
        );
        notifyApproversOfEmployeeAction(
                employee,
                saved.getId(),
                "ACCESS_REQUEST_DECLINED",
                "Approved access declined by " + employee.getName(),
                employee.getName() + " declined approved request #" + saved.getId() + " before provisioning.",
                "emp-decline:" + saved.getId()
        );
        return toApprovalResponse(saved);
    }

    @Transactional(noRollbackFor = ConflictException.class)
    public AccessGrantResponse requestAccessRemoval(
            UserPrincipal principal,
            Long grantId,
            RevokeGrantRequest payload
    ) {
        return accessGrantService.initiateGrantRevocation(
                grantId,
                RevocationInitiatorType.EMPLOYEE_REQUESTED_REMOVAL,
                principal,
                payload != null ? payload.reason() : null
        );
    }

    private void recomputeEmployeeStatusIfNoActiveWork(Employee employee) {
        if (employee.getStatus() != EmployeeStatus.PROVISIONING) {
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
        boolean hasActiveGrants = accessGrantRepository
                .findAllByEmployeeIdOrderByGrantedAtDesc(employee.getId())
                .stream()
                .anyMatch(g -> g.getStatus() == AccessGrantStatus.ACTIVE);
        employee.setStatus(hasActiveGrants ? EmployeeStatus.PROVISIONED : EmployeeStatus.DRAFT);
        employeeRepository.save(employee);
    }

    private void cancelEligibleTasksForApproval(
            Long approvalRequestId,
            String errorCode,
            String message,
            String actor
    ) {
        for (ProvisioningTask task : provisioningTaskRepository.findAllByApprovalRequestIdForUpdate(approvalRequestId)) {
            if (task.getStatus() == ProvisioningTaskStatus.PENDING
                    || task.getStatus() == ProvisioningTaskStatus.FAILED_RETRYING) {
                task.setStatus(ProvisioningTaskStatus.CANCELLED);
                task.setLockedUntil(null);
                task.setErrorCode(errorCode);
                task.setErrorMessage(message);
                provisioningTaskRepository.save(task);
                auditService.record(
                        actor,
                        "PROVISIONING_TASK_CANCELLED",
                        "PROVISIONING_TASK",
                        String.valueOf(task.getId()),
                        Map.of("reason", errorCode, "approvalRequestId", approvalRequestId)
                );
            }
        }
    }

    private void notifyApproversOfEmployeeAction(
            Employee employee,
            Long approvalRequestId,
            String type,
            String title,
            String msg,
            String dedupeKey
    ) {
        if (employee.getManager() != null) {
            notificationService.notifyUser(
                    employee.getManager().getId(),
                    type,
                    title,
                    msg,
                    "APPROVAL_REQUEST",
                    approvalRequestId,
                    dedupeKey
            );
        }
        notificationService.notifyHrAdmins(
                type,
                title,
                msg,
                "APPROVAL_REQUEST",
                approvalRequestId,
                dedupeKey
        );
    }

    @Transactional(readOnly = true)
    public List<EmployeeActivityItemResponse> getActivity(UserPrincipal principal) {
        Employee employee = resolveEmployee(principal);
        return buildActivity(employee.getId());
    }

    private Employee resolveEmployee(UserPrincipal principal) {
        if (principal == null || principal.id() == null) {
            throw new ResourceNotFoundException("Employee profile is not linked to your account.");
        }
        return employeeRepository.findByUserId(principal.id())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Employee profile is not linked to your account. Contact HR."
                ));
    }

    private List<EmployeeActivityItemResponse> buildActivity(Long employeeId) {
        List<EmployeeActivityItemResponse> items = new ArrayList<>();
        for (ApprovalRequest req : approvalRequestRepository.findAllByEmployeeIdOrderByCreatedAtDesc(employeeId)) {
            Instant ts = req.getDecidedAt() != null ? req.getDecidedAt() : req.getCreatedAt();
            String summary = req.getDecisionReason() != null && !req.getDecisionReason().isBlank()
                    ? req.getDecisionReason()
                    : req.getLifecycleAction().name() + " access request";
            items.add(new EmployeeActivityItemResponse(
                    "REQ-" + req.getId(),
                    "ACCESS_REQUEST",
                    req.getLifecycleAction().name() + " Request #" + req.getId(),
                    summary,
                    req.getStatus().name(),
                    ts
            ));
        }
        for (ProvisioningTask task : provisioningTaskRepository.findAllByEmployeeIdOrderByCreatedAtDesc(employeeId)) {
            Instant ts = task.getExecutedAt() != null ? task.getExecutedAt() : task.getCreatedAt();
            items.add(new EmployeeActivityItemResponse(
                    "TASK-" + task.getId(),
                    "PROVISIONING",
                    task.getTargetSystem().name() + " " + task.getOperation().name(),
                    task.getEntitlementKey() != null ? task.getEntitlementKey() : "Lifecycle provisioning step",
                    task.getStatus().name(),
                    ts
            ));
        }
        items.sort(Comparator.comparing(
                EmployeeActivityItemResponse::timestamp,
                Comparator.nullsLast(Comparator.reverseOrder())
        ));
        return items;
    }

    private PolicySimulationResponse buildPlanForRequest(PolicyApp targetSystem, String entitlement) {
        PolicyActionType actionType = switch (targetSystem) {
            case GITHUB -> PolicyActionType.ADD_TO_TEAM;
            case DISCORD -> PolicyActionType.ASSIGN_ROLE;
            case EMAIL -> PolicyActionType.SEND_EMAIL;
            case SLACK -> PolicyActionType.ADD_TO_TEAM;
        };
        Map<String, String> params = switch (targetSystem) {
            case GITHUB -> Map.of("team", entitlement);
            case DISCORD -> Map.of("role", entitlement);
            case EMAIL -> Map.of("entitlement", entitlement);
            case SLACK -> Map.of("channel", entitlement);
        };
        PolicySimulationResponse.SimulatedAction action = new PolicySimulationResponse.SimulatedAction(
                targetSystem,
                actionType,
                params,
                List.of()
        );
        return new PolicySimulationResponse(
                List.of(),
                List.of(),
                List.of(action),
                true,
                null,
                List.of()
        );
    }

    private ApprovalResponse toApprovalResponse(ApprovalRequest req) {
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
            throw new IllegalStateException("Failed to serialize access request plan.", ex);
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
}
