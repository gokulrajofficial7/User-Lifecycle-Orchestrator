package com.ulo.employees;

import com.ulo.approvals.ApprovalRequest;
import com.ulo.approvals.ApprovalRequestRepository;
import com.ulo.approvals.ApprovalStatus;
import com.ulo.audit.AuditService;
import com.ulo.auth.TokenRevocationService;
import com.ulo.auth.UserPrincipal;
import com.ulo.common.exception.BadRequestException;
import com.ulo.common.exception.ConflictException;
import com.ulo.common.exception.ForbiddenException;
import com.ulo.common.exception.ResourceNotFoundException;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantResponse;
import com.ulo.grants.AccessGrantService;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.grants.RevocationInitiatorType;
import com.ulo.grants.RevocationOperationStatus;
import com.ulo.policies.PolicyActionType;
import com.ulo.provisioning.ProvisioningTask;
import com.ulo.provisioning.ProvisioningTaskRepository;
import com.ulo.provisioning.ProvisioningTaskStatus;
import com.ulo.users.AccountSecurityStatus;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AccountSecurityService {

    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final ApprovalRequestRepository approvalRequestRepository;
    private final ProvisioningTaskRepository provisioningTaskRepository;
    private final AccessGrantRepository accessGrantRepository;
    private final AccessGrantService accessGrantService;
    private final TokenRevocationService tokenRevocationService;
    private final AuditService auditService;

    public AccountSecurityService(
            EmployeeRepository employeeRepository,
            UserRepository userRepository,
            ApprovalRequestRepository approvalRequestRepository,
            ProvisioningTaskRepository provisioningTaskRepository,
            AccessGrantRepository accessGrantRepository,
            AccessGrantService accessGrantService,
            TokenRevocationService tokenRevocationService,
            AuditService auditService
    ) {
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.approvalRequestRepository = approvalRequestRepository;
        this.provisioningTaskRepository = provisioningTaskRepository;
        this.accessGrantRepository = accessGrantRepository;
        this.accessGrantService = accessGrantService;
        this.tokenRevocationService = tokenRevocationService;
        this.auditService = auditService;
    }

    @Transactional
    public EmployeeResponse suspendAccount(Long employeeId, String rawReason, UserPrincipal principal) {
        requireHrAdmin(principal);
        String reason = normalizeReason(rawReason);

        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        User targetUser = resolveLinkedUser(employee);

        if (targetUser != null && targetUser.getId().equals(principal.id())) {
            throw new BadRequestException("You cannot suspend your own administrator account.");
        }
        if (employee.getAccountSecurityStatus() == AccountSecurityStatus.SUSPENDED
                || (targetUser != null && targetUser.getAccountSecurityStatus() == AccountSecurityStatus.SUSPENDED)) {
            throw new ConflictException("Account is already suspended.");
        }
        if (targetUser != null
                && targetUser.getRole() == Role.HR_ADMIN
                && userRepository.countByRoleAndActiveTrueAndAccountSecurityStatus(
                        Role.HR_ADMIN, AccountSecurityStatus.ACTIVE) <= 1) {
            throw new ConflictException("Cannot suspend the last active HR_ADMIN account.");
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        auditService.record(
                principal.email(),
                "ACCOUNT_SUSPENSION_REQUESTED",
                "EMPLOYEE",
                String.valueOf(employee.getId()),
                Map.of(
                        "employeeId", employee.getId(),
                        "actorId", principal.id(),
                        "actorRole", principal.role().name(),
                        "reason", reason
                )
        );

        Long invalidatedUserId = null;
        if (targetUser != null) {
            targetUser.setAccountSecurityStatus(AccountSecurityStatus.SUSPENDED);
            targetUser.setTokenVersion(targetUser.getTokenVersion() + 1L);
            targetUser.setSuspendedAt(now);
            targetUser.setSuspendedByUserId(principal.id());
            targetUser.setSuspensionReason(reason);
            userRepository.save(targetUser);
            invalidatedUserId = targetUser.getId();

            auditService.record(
                    principal.email(),
                    "USER_SESSIONS_INVALIDATED",
                    "USER",
                    String.valueOf(targetUser.getId()),
                    Map.of(
                            "employeeId", employee.getId(),
                            "tokenVersion", targetUser.getTokenVersion(),
                            "reason", "emergency_suspension"
                    )
            );
        }

        employee.setAccountSecurityStatus(AccountSecurityStatus.SUSPENDED);
        employee.setSuspendedAt(now);
        employee.setSuspendedByName(principal.name());
        employee.setSuspensionReason(reason);
        Employee savedEmployee = employeeRepository.save(employee);

        for (ApprovalRequest pending : approvalRequestRepository.findAllByEmployeeIdAndStatus(
                employee.getId(), ApprovalStatus.PENDING)) {
            pending.setStatus(ApprovalStatus.CANCELLED);
            pending.setDecidedAt(now);
            pending.setDecisionReason("Cancelled due to emergency account suspension: " + reason);
            approvalRequestRepository.save(pending);
            auditService.record(
                    principal.email(),
                    "APPROVAL_CANCELLED",
                    "APPROVAL_REQUEST",
                    String.valueOf(pending.getId()),
                    Map.of("employeeId", employee.getId(), "reason", "emergency_suspension")
            );
        }

        List<Long> cancelledTaskIds = new ArrayList<>();
        for (ProvisioningTask task : provisioningTaskRepository.findAllByEmployeeIdAndStatusIn(
                employee.getId(),
                List.of(ProvisioningTaskStatus.PENDING, ProvisioningTaskStatus.FAILED_RETRYING))) {
            if (isProvisioningOperation(task.getOperation())) {
                task.setStatus(ProvisioningTaskStatus.CANCELLED);
                task.setLockedUntil(null);
                task.setErrorCode("ACCOUNT_SUSPENDED");
                task.setErrorMessage("Cancelled due to emergency account suspension: " + reason);
                provisioningTaskRepository.save(task);
                cancelledTaskIds.add(task.getId());
                auditService.record(
                        principal.email(),
                        "PROVISIONING_TASK_CANCELLED",
                        "PROVISIONING_TASK",
                        String.valueOf(task.getId()),
                        Map.of("employeeId", employee.getId(), "reason", "emergency_suspension")
                );
            }
        }

        List<Long> queuedGrantIds = new ArrayList<>();
        for (AccessGrant grant : accessGrantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(employee.getId())) {
            if ((grant.getStatus() == AccessGrantStatus.ACTIVE || grant.getStatus() == AccessGrantStatus.PENDING_USER)
                    && grant.getRevocationStatus() != RevocationOperationStatus.REQUESTED
                    && grant.getRevocationStatus() != RevocationOperationStatus.QUEUED
                    && grant.getRevocationStatus() != RevocationOperationStatus.EXECUTING) {
                AccessGrantResponse revRes = accessGrantService.initiateGrantRevocation(
                        grant.getId(),
                        RevocationInitiatorType.SYSTEM_INITIATED_REVOCATION,
                        principal,
                        "Emergency suspension: " + reason
                );
                queuedGrantIds.add(revRes.id());
            }
        }

        Map<String, Object> completedPayload = new LinkedHashMap<>();
        completedPayload.put("employeeId", savedEmployee.getId());
        if (invalidatedUserId != null) {
            completedPayload.put("userId", invalidatedUserId);
        }
        completedPayload.put("actorId", principal.id());
        completedPayload.put("actorRole", principal.role().name());
        completedPayload.put("reason", reason);
        completedPayload.put("cancelledTaskIds", cancelledTaskIds);
        completedPayload.put("queuedGrantIds", queuedGrantIds);
        auditService.record(
                principal.email(),
                "ACCOUNT_SUSPENDED",
                "EMPLOYEE",
                String.valueOf(savedEmployee.getId()),
                completedPayload
        );

        return EmployeeResponse.from(savedEmployee);
    }

    @Transactional
    public EmployeeResponse reactivateAccount(Long employeeId, String rawReason, UserPrincipal principal) {
        requireHrAdmin(principal);
        String reason = normalizeReason(rawReason);

        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        User targetUser = resolveLinkedUser(employee);

        boolean isSuspended = employee.getAccountSecurityStatus() == AccountSecurityStatus.SUSPENDED
                || (targetUser != null && targetUser.getAccountSecurityStatus() == AccountSecurityStatus.SUSPENDED);
        if (!isSuspended) {
            throw new ConflictException("Account is not currently suspended.");
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        auditService.record(
                principal.email(),
                "ACCOUNT_REACTIVATION_REQUESTED",
                "EMPLOYEE",
                String.valueOf(employee.getId()),
                Map.of(
                        "employeeId", employee.getId(),
                        "actorId", principal.id(),
                        "actorRole", principal.role().name(),
                        "reason", reason
                )
        );

        if (targetUser != null) {
            targetUser.setAccountSecurityStatus(AccountSecurityStatus.ACTIVE);
            // Increment tokenVersion again so previously issued tokens remain permanently invalid.
            targetUser.setTokenVersion(targetUser.getTokenVersion() + 1L);
            targetUser.setReactivatedAt(now);
            targetUser.setReactivatedByUserId(principal.id());
            targetUser.setReactivationReason(reason);
            userRepository.save(targetUser);
        }

        employee.setAccountSecurityStatus(AccountSecurityStatus.ACTIVE);
        employee.setReactivatedAt(now);
        employee.setReactivatedByName(principal.name());
        employee.setReactivationReason(reason);
        Employee savedEmployee = employeeRepository.save(employee);

        auditService.record(
                principal.email(),
                "ACCOUNT_REACTIVATED",
                "EMPLOYEE",
                String.valueOf(savedEmployee.getId()),
                Map.of(
                        "employeeId", savedEmployee.getId(),
                        "actorId", principal.id(),
                        "actorRole", principal.role().name(),
                        "reason", reason
                )
        );

        return EmployeeResponse.from(savedEmployee);
    }

    private void requireHrAdmin(UserPrincipal principal) {
        if (principal == null || principal.role() != Role.HR_ADMIN) {
            throw new ForbiddenException("Only HR_ADMIN can perform emergency account security actions.");
        }
    }

    private String normalizeReason(String rawReason) {
        if (rawReason == null || rawReason.trim().length() < 3) {
            throw new BadRequestException("A reason of at least 3 characters is required.");
        }
        return rawReason.trim();
    }

    private User resolveLinkedUser(Employee employee) {
        if (employee.getUserId() != null) {
            User byId = userRepository.findById(employee.getUserId()).orElse(null);
            if (byId != null) {
                return byId;
            }
        }
        return userRepository.findByEmailIgnoreCase(employee.getEmail()).orElse(null);
    }

    private boolean isProvisioningOperation(PolicyActionType op) {
        return op == PolicyActionType.ADD_TO_TEAM
                || op == PolicyActionType.ASSIGN_ROLE
                || op == PolicyActionType.SEND_EMAIL
                || op == PolicyActionType.NOTIFY;
    }
}
