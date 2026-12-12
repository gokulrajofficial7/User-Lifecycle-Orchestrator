package com.ulo.provisioning;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.approvals.ApprovalRequest;
import com.ulo.approvals.ApprovalRequestRepository;
import com.ulo.approvals.ProvisioningPlanDispatcher;
import com.ulo.audit.AuditService;
import com.ulo.auth.AccessControlService;
import com.ulo.auth.RecoveryEmailService;
import com.ulo.auth.UserPrincipal;
import com.ulo.common.exception.ConflictException;
import com.ulo.common.exception.ForbiddenException;
import com.ulo.common.exception.ResourceNotFoundException;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmployeeStatusService;
import com.ulo.notifications.NotificationService;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicySimulationResponse;
import com.ulo.users.AccountSecurityStatus;
import com.ulo.users.Role;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

@Service
public class ProvisioningService implements ProvisioningPlanDispatcher {

    private static final long LOCK_SECONDS = 120L;
    private static final long BASE_RETRY_SECONDS = 30L;

    private final ProvisioningTaskRepository taskRepository;
    private final EmployeeRepository employeeRepository;
    private final ApprovalRequestRepository approvalRequestRepository;
    private final AccessControlService accessControlService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<ConnectorExecutor> connectorExecutorProvider;
    private final ObjectProvider<GrantReconciliationHook> grantHookProvider;
    @Autowired(required = false)
    private NotificationService notificationService;
    @Autowired(required = false)
    private RecoveryEmailService recoveryEmailService;
    @Autowired(required = false)
    private EmployeeStatusService employeeStatusService;

    public ProvisioningService(ProvisioningTaskRepository taskRepository,
                               EmployeeRepository employeeRepository,
                               ApprovalRequestRepository approvalRequestRepository,
                               AccessControlService accessControlService,
                               AuditService auditService,
                               ObjectMapper objectMapper,
                               ObjectProvider<ConnectorExecutor> connectorExecutorProvider,
                               ObjectProvider<GrantReconciliationHook> grantHookProvider) {
        this.taskRepository = taskRepository;
        this.employeeRepository = employeeRepository;
        this.approvalRequestRepository = approvalRequestRepository;
        this.accessControlService = accessControlService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.connectorExecutorProvider = connectorExecutorProvider;
        this.grantHookProvider = grantHookProvider;
    }

    @Override
    @Transactional
    public int dispatchPlan(Employee employee, PolicySimulationResponse plan, Long approvalRequestId, String actor) {
        // Cancel stale pending/retrying tasks from earlier plan versions
        List<ProvisioningTask> activeTasks = taskRepository.findAllByEmployeeIdAndStatusIn(
                employee.getId(),
                List.of(ProvisioningTaskStatus.PENDING, ProvisioningTaskStatus.FAILED_RETRYING)
        );
        for (ProvisioningTask stale : activeTasks) {
            if (stale.getPlanVersion() < employee.getPlanVersion()) {
                stale.setStatus(ProvisioningTaskStatus.CANCELLED);
                stale.setErrorCode("STALE_PLAN");
                stale.setErrorMessage("Cancelled by newer plan v" + employee.getPlanVersion());
                taskRepository.save(stale);
                auditService.record(
                        actor,
                        "PROVISIONING_TASK_CANCELLED",
                        "PROVISIONING_TASK",
                        String.valueOf(stale.getId()),
                        Map.of("reason", "stale_plan", "newPlanVersion", employee.getPlanVersion())
                );
            }
        }

        ApprovalRequest approvalRef = approvalRequestId != null
                ? approvalRequestRepository.getReferenceById(approvalRequestId)
                : null;

        int created = 0;
        for (PolicySimulationResponse.SimulatedAction action : plan.actions()) {
            String entitlementKey = resolveEntitlementKey(action);
            String idempotencyKey = buildIdempotencyKey(
                    employee.getId(),
                    employee.getPlanVersion(),
                    action.app().name(),
                    action.type().name(),
                    entitlementKey
            );
            if (taskRepository.existsByIdempotencyKey(idempotencyKey)) {
                continue;
            }

            ProvisioningTask task = new ProvisioningTask();
            task.setEmployee(employee);
            task.setApprovalRequest(approvalRef);
            task.setTargetSystem(action.app());
            task.setOperation(action.type());
            task.setEntitlementKey(entitlementKey);
            task.setPlanVersion(employee.getPlanVersion());
            task.setParamsJson(serializeParams(action.params()));
            task.setIdempotencyKey(idempotencyKey);
            task.setStatus(ProvisioningTaskStatus.PENDING);
            task.setMaxAttempts(3);

            ProvisioningTask saved = taskRepository.save(task);
            created++;

            auditService.record(
                    actor,
                    "PROVISIONING_TASK_CREATED",
                    "PROVISIONING_TASK",
                    String.valueOf(saved.getId()),
                    Map.of(
                            "employeeId", employee.getId(),
                            "targetSystem", saved.getTargetSystem().name(),
                            "operation", saved.getOperation().name(),
                            "planVersion", saved.getPlanVersion()
                    )
            );
        }
        return created;
    }

    @Transactional
    public int recoverExpiredLeases(int batchSize, String actor) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        List<ProvisioningTask> expired = taskRepository.findExpiredRunningTasksForUpdate(
                now,
                PageRequest.of(0, Math.min(Math.max(batchSize, 1), 50))
        );
        if (expired.isEmpty()) {
            return 0;
        }
        ConnectorExecutor executor = connectorExecutorProvider.getIfAvailable();
        GrantReconciliationHook grantHook = grantHookProvider.getIfAvailable();
        int recovered = 0;

        for (ProvisioningTask task : expired) {
            recovered++;
            Employee employee = task.getEmployee();
            auditService.record(
                    actor,
                    "PROVISIONING_TASK_LEASE_EXPIRED",
                    "PROVISIONING_TASK",
                    String.valueOf(task.getId()),
                    Map.of("employeeId", employee.getId(), "attemptCount", task.getAttemptCount())
            );

            if (executor != null && executor.verify(task, employee)) {
                task.setStatus(ProvisioningTaskStatus.DONE);
                task.setExecutedAt(now);
                task.setLockedUntil(null);
                task.setErrorCode(null);
                task.setErrorMessage(null);
                taskRepository.save(task);
                if (grantHook != null) {
                    grantHook.onTaskSucceeded(task, employee, ConnectorOutcome.ok(employee.getEmployeeCode()));
                }
                auditService.record(
                        actor,
                        "PROVISIONING_TASK_DONE",
                        "PROVISIONING_TASK",
                        String.valueOf(task.getId()),
                        Map.of("employeeId", employee.getId(), "recoveredViaVerify", true)
                );
            } else if (task.getAttemptCount() < task.getMaxAttempts()) {
                long backoffSeconds = BASE_RETRY_SECONDS * (1L << Math.max(0, task.getAttemptCount() - 1));
                task.setStatus(ProvisioningTaskStatus.FAILED_RETRYING);
                task.setNextRetryAt(now.plusSeconds(backoffSeconds).truncatedTo(ChronoUnit.MICROS));
                task.setLockedUntil(null);
                task.setErrorCode("LEASE_EXPIRED");
                task.setErrorMessage("Worker lease expired while RUNNING; scheduled for retry");
                taskRepository.save(task);
                auditService.record(
                        actor,
                        "PROVISIONING_TASK_RETRY_SCHEDULED",
                        "PROVISIONING_TASK",
                        String.valueOf(task.getId()),
                        Map.of("attempt", task.getAttemptCount(), "errorCode", "LEASE_EXPIRED")
                );
            } else {
                task.setStatus(ProvisioningTaskStatus.DEAD);
                task.setLockedUntil(null);
                task.setErrorCode("LEASE_EXPIRED");
                task.setErrorMessage("Worker lease expired and max attempts reached");
                taskRepository.save(task);
                if (grantHook != null) {
                    grantHook.onTaskFailed(task, employee, true);
                }
                auditService.record(
                        actor,
                        "PROVISIONING_TASK_DEAD",
                        "PROVISIONING_TASK",
                        String.valueOf(task.getId()),
                        Map.of("attempt", task.getAttemptCount(), "errorCode", "LEASE_EXPIRED")
                );
            }
            reconcileEmployeeStatus(employee, actor);
        }
        return recovered;
    }

    @Transactional
    public int runDueTasks(int batchSize, String actor) {
        recoverExpiredLeases(batchSize, actor);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        List<ProvisioningTask> claimed = taskRepository.findDueTasksForUpdate(
                now,
                PageRequest.of(0, Math.min(Math.max(batchSize, 1), 50))
        );

        for (ProvisioningTask task : claimed) {
            task.setStatus(ProvisioningTaskStatus.RUNNING);
            task.setLockedUntil(now.plusSeconds(LOCK_SECONDS));
            task.setAttemptCount(task.getAttemptCount() + 1);
            taskRepository.save(task);
        }

        ConnectorExecutor executor = connectorExecutorProvider.getIfAvailable();
        GrantReconciliationHook grantHook = grantHookProvider.getIfAvailable();

        for (ProvisioningTask claimedTask : claimed) {
            if (grantHook != null) {
                grantHook.onTaskRunning(claimedTask, claimedTask.getEmployee());
            }
        }

        int processed = 0;
        for (ProvisioningTask task : claimed) {
            processed++;
            Employee employee = task.getEmployee();

            if (task.getPlanVersion() < employee.getPlanVersion()) {
                task.setStatus(ProvisioningTaskStatus.CANCELLED);
                task.setLockedUntil(null);
                task.setErrorCode("STALE_PLAN");
                task.setErrorMessage("Skipped execution because employee planVersion advanced to v" + employee.getPlanVersion());
                taskRepository.save(task);
                auditService.record(
                        actor,
                        "PROVISIONING_TASK_CANCELLED",
                        "PROVISIONING_TASK",
                        String.valueOf(task.getId()),
                        Map.of("reason", "stale_plan_at_execution")
                );
                continue;
            }

            if (task.getApprovalRequest() != null
                    && (task.getApprovalRequest().getStatus() == com.ulo.approvals.ApprovalStatus.WITHDRAWN
                    || task.getApprovalRequest().getStatus() == com.ulo.approvals.ApprovalStatus.DECLINED
                    || task.getApprovalRequest().getStatus() == com.ulo.approvals.ApprovalStatus.CANCELLED)) {
                task.setStatus(ProvisioningTaskStatus.CANCELLED);
                task.setLockedUntil(null);
                task.setErrorCode("APPROVAL_" + task.getApprovalRequest().getStatus().name());
                task.setErrorMessage("Skipped execution because approval was " + task.getApprovalRequest().getStatus().name());
                taskRepository.save(task);
                auditService.record(
                        actor,
                        "PROVISIONING_TASK_CANCELLED",
                        "PROVISIONING_TASK",
                        String.valueOf(task.getId()),
                        Map.of("reason", "approval_" + task.getApprovalRequest().getStatus().name())
                );
                continue;
            }

            boolean isProvisioningOp = task.getOperation() == PolicyActionType.ADD_TO_TEAM
                    || task.getOperation() == PolicyActionType.ASSIGN_ROLE
                    || task.getOperation() == PolicyActionType.SEND_EMAIL
                    || task.getOperation() == PolicyActionType.NOTIFY;
            if (isProvisioningOp && employee.getAccountSecurityStatus() == AccountSecurityStatus.SUSPENDED) {
                task.setStatus(ProvisioningTaskStatus.CANCELLED);
                task.setLockedUntil(null);
                task.setErrorCode("ACCOUNT_SUSPENDED");
                task.setErrorMessage("Skipped provisioning because employee account is suspended");
                taskRepository.save(task);
                auditService.record(
                        actor,
                        "PROVISIONING_TASK_CANCELLED",
                        "PROVISIONING_TASK",
                        String.valueOf(task.getId()),
                        Map.of("reason", "account_suspended", "employeeId", employee.getId())
                );
                continue;
            }

            ConnectorOutcome outcome;
            if (task.getAttemptCount() > 1 && executor != null && executor.verify(task, employee)) {
                outcome = ConnectorOutcome.revokedVerified(employee.getEmployeeCode(), false);
            } else {
                outcome = executor != null
                        ? executor.execute(task, employee)
                        : ConnectorOutcome.permanentError("NO_CONNECTOR", "No connector executor is registered");
            }

            if (outcome.success()) {
                String mode = outcome.simulated() ? "SIMULATED" : "REAL";
                task.setStatus(ProvisioningTaskStatus.DONE);
                task.setExecutionMode(mode);
                task.setExecutedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
                task.setLockedUntil(null);
                task.setErrorCode(null);
                task.setErrorMessage(null);
                taskRepository.save(task);

                if (grantHook != null) {
                    grantHook.onTaskSucceeded(task, employee, outcome);
                }

                auditService.record(
                        actor,
                        "PROVISIONING_TASK_DONE",
                        "PROVISIONING_TASK",
                        String.valueOf(task.getId()),
                        Map.of(
                                "employeeId", employee.getId(),
                                "targetSystem", task.getTargetSystem().name(),
                                "executionMode", mode
                        )
                );

                if (notificationService != null) {
                    notificationService.notifyHrAdmins(
                            "PROVISIONING_DONE",
                            "Task completed: " + employee.getName(),
                            task.getTargetSystem().name() + " " + task.getOperation().name() + " completed.",
                            "EMPLOYEE",
                            employee.getId(),
                            "task:done:" + task.getId()
                    );
                }
                if (recoveryEmailService != null && task.getTargetSystem() != com.ulo.policies.PolicyApp.EMAIL) {
                    recoveryEmailService.sendLifecycleEmail(
                            employee.getEmail(),
                            "Orchestrator — " + task.getTargetSystem().name() + " access updated",
                            "Access Update: " + task.getTargetSystem().name(),
                            "Hello " + employee.getName() + ", your " + task.getTargetSystem().name()
                                    + " lifecycle task (" + task.getOperation().name() + " · " + task.getEntitlementKey()
                                    + ") has completed."
                    );
                }
            } else if (outcome.transientFailure() && task.getAttemptCount() < task.getMaxAttempts()) {
                long backoffSeconds = BASE_RETRY_SECONDS * (1L << (task.getAttemptCount() - 1));
                task.setStatus(ProvisioningTaskStatus.FAILED_RETRYING);
                task.setNextRetryAt(Instant.now().plusSeconds(backoffSeconds).truncatedTo(ChronoUnit.MICROS));
                task.setLockedUntil(null);
                task.setErrorCode(outcome.errorCode());
                task.setErrorMessage(outcome.sanitizedError());
                taskRepository.save(task);

                auditService.record(
                        actor,
                        "PROVISIONING_TASK_RETRY_SCHEDULED",
                        "PROVISIONING_TASK",
                        String.valueOf(task.getId()),
                        Map.of("attempt", task.getAttemptCount(), "errorCode", String.valueOf(outcome.errorCode()))
                );
            } else {
                task.setStatus(ProvisioningTaskStatus.DEAD);
                task.setLockedUntil(null);
                task.setErrorCode(outcome.errorCode());
                task.setErrorMessage(outcome.sanitizedError());
                taskRepository.save(task);
                if (grantHook != null) {
                    grantHook.onTaskFailed(task, employee, true);
                }

                auditService.record(
                        actor,
                        "PROVISIONING_TASK_DEAD",
                        "PROVISIONING_TASK",
                        String.valueOf(task.getId()),
                        Map.of("attempt", task.getAttemptCount(), "errorCode", String.valueOf(outcome.errorCode()))
                );

                if (notificationService != null) {
                    notificationService.notifyHrAdmins(
                            "PROVISIONING_DEAD",
                            "Provisioning failed: " + employee.getName(),
                            task.getTargetSystem().name() + " " + task.getOperation().name()
                                    + " moved to DEAD (" + outcome.errorCode() + ").",
                            "PROVISIONING_TASK",
                            task.getId(),
                            "task:dead:" + task.getId()
                    );
                }
            }

            reconcileEmployeeStatus(employee, actor);
        }

        return processed;
    }

    @Transactional(readOnly = true)
    public List<ProvisioningTaskResponse> listTasks(Long employeeId, ProvisioningTaskStatus status, UserPrincipal principal) {
        List<ProvisioningTask> rows;
        if (principal.role() == Role.HR_ADMIN) {
            if (employeeId != null) {
                rows = taskRepository.findAllByEmployeeIdOrderByCreatedAtDesc(employeeId);
            } else if (status != null) {
                rows = taskRepository.findAllByStatusOrderByCreatedAtDesc(status);
            } else {
                rows = taskRepository.findAllByOrderByCreatedAtDesc();
            }
        } else {
            rows = taskRepository.findByEmployeeManagerIdOrderByCreatedAtDesc(principal.id());
            if (employeeId != null) {
                rows = rows.stream().filter(t -> t.getEmployee().getId().equals(employeeId)).toList();
            }
            if (status != null) {
                rows = rows.stream().filter(t -> t.getStatus() == status).toList();
            }
        }
        return rows.stream().map(ProvisioningTaskResponse::from).toList();
    }

    @Transactional
    public ProvisioningTaskResponse retryTask(Long id, UserPrincipal principal) {
        ProvisioningTask task = taskRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Provisioning task not found"));
        authorizeTaskAccess(task, principal);
        if (task.getStatus() != ProvisioningTaskStatus.FAILED_RETRYING
                && task.getStatus() != ProvisioningTaskStatus.DEAD) {
            throw new ConflictException("Only FAILED_RETRYING or DEAD tasks can be retried");
        }
        task.setStatus(ProvisioningTaskStatus.PENDING);
        task.setNextRetryAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        task.setLockedUntil(null);
        if (task.getAttemptCount() >= task.getMaxAttempts()) {
            task.setMaxAttempts(task.getAttemptCount() + 1);
        }
        ProvisioningTask saved = taskRepository.save(task);
        auditService.record(
                principal.email(),
                "PROVISIONING_TASK_RETRIED",
                "PROVISIONING_TASK",
                String.valueOf(saved.getId()),
                Map.of("employeeId", saved.getEmployee().getId())
        );
        return ProvisioningTaskResponse.from(saved);
    }

    @Transactional
    public ProvisioningTaskResponse cancelTask(Long id, UserPrincipal principal) {
        ProvisioningTask task = taskRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Provisioning task not found"));
        authorizeTaskAccess(task, principal);
        if (task.getStatus() != ProvisioningTaskStatus.PENDING
                && task.getStatus() != ProvisioningTaskStatus.FAILED_RETRYING) {
            throw new ConflictException("Only PENDING or FAILED_RETRYING tasks can be cancelled");
        }
        task.setStatus(ProvisioningTaskStatus.CANCELLED);
        task.setLockedUntil(null);
        ProvisioningTask saved = taskRepository.save(task);
        auditService.record(
                principal.email(),
                "PROVISIONING_TASK_CANCELLED",
                "PROVISIONING_TASK",
                String.valueOf(saved.getId()),
                Map.of("employeeId", saved.getEmployee().getId(), "reason", "manual_cancel")
        );
        return ProvisioningTaskResponse.from(saved);
    }

    private void reconcileEmployeeStatus(Employee employee, String actor) {
        if (employeeStatusService != null) {
            employeeStatusService.recomputeStatus(employee, actor);
            return;
        }
        List<ProvisioningTask> planTasks = taskRepository.findAllByEmployeeIdAndPlanVersion(
                employee.getId(), employee.getPlanVersion()
        );
        if (planTasks.isEmpty()) {
            return;
        }
        boolean anyDead = planTasks.stream().anyMatch(t -> t.getStatus() == ProvisioningTaskStatus.DEAD);
        if (anyDead) {
            employee.setStatus(EmployeeStatus.PARTIAL_FAILURE);
            employeeRepository.save(employee);
            return;
        }
        boolean allDone = planTasks.stream().allMatch(t -> t.getStatus() == ProvisioningTaskStatus.DONE);
        if (allDone) {
            boolean isLeaverPlan = planTasks.stream().allMatch(t ->
                    t.getOperation() == PolicyActionType.REMOVE_FROM_TEAM
                            || t.getOperation() == PolicyActionType.REMOVE_ROLE
                            || t.getOperation() == PolicyActionType.KICK
            );
            employee.setStatus(isLeaverPlan ? EmployeeStatus.REVOKED : EmployeeStatus.PROVISIONED);
            employeeRepository.save(employee);
        }
    }

    private void authorizeTaskAccess(ProvisioningTask task, UserPrincipal principal) {
        Long managerId = task.getEmployee().getManager() != null ? task.getEmployee().getManager().getId() : null;
        if (!accessControlService.canAccessEmployee(principal, managerId)) {
            throw new ForbiddenException("Access denied");
        }
    }

    private String resolveEntitlementKey(PolicySimulationResponse.SimulatedAction action) {
        if (action.params() != null && !action.params().isEmpty()) {
            return action.params().values().iterator().next();
        }
        return action.type().name();
    }

    private String buildIdempotencyKey(Long employeeId, Long planVersion, String app, String op, String key) {
        String raw = "emp:" + employeeId + ":v" + planVersion + ":" + app + ":" + op + ":" + key;
        return raw.length() <= 128 ? raw : raw.substring(0, 128);
    }

    private String serializeParams(Map<String, String> params) {
        try {
            return objectMapper.writeValueAsString(params != null ? params : Map.of());
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }
}
