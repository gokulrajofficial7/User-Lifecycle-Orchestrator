package com.ulo.grants;

import com.ulo.audit.AuditService;
import com.ulo.auth.UserPrincipal;
import com.ulo.employees.Employee;
import com.ulo.policies.PolicyActionType;
import com.ulo.provisioning.ConnectorOutcome;
import com.ulo.provisioning.GrantReconciliationHook;
import com.ulo.provisioning.ProvisioningTask;
import com.ulo.users.Role;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

@Service
public class AccessGrantService implements GrantReconciliationHook {

    private final AccessGrantRepository grantRepository;
    private final AuditService auditService;

    public AccessGrantService(AccessGrantRepository grantRepository, AuditService auditService) {
        this.grantRepository = grantRepository;
        this.auditService = auditService;
    }

    @Override
    @Transactional
    public void onTaskSucceeded(ProvisioningTask task, Employee employee, ConnectorOutcome outcome) {
        PolicyActionType op = task.getOperation();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        if (op == PolicyActionType.ADD_TO_TEAM || op == PolicyActionType.ASSIGN_ROLE) {
            AccessGrant grant = grantRepository
                    .findFirstByEmployeeIdAndTargetSystemAndEntitlementKeyAndStatusIn(
                            employee.getId(),
                            task.getTargetSystem(),
                            task.getEntitlementKey(),
                            List.of(AccessGrantStatus.ACTIVE, AccessGrantStatus.PENDING_USER)
                    )
                    .orElseGet(AccessGrant::new);

            grant.setEmployee(employee);
            grant.setTargetSystem(task.getTargetSystem());
            grant.setEntitlementKey(task.getEntitlementKey());
            grant.setExternalAccountId(outcome.externalAccountId());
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
                            "entitlementKey", saved.getEntitlementKey()
                    )
            );
            return;
        }

        if (op == PolicyActionType.REMOVE_FROM_TEAM || op == PolicyActionType.REMOVE_ROLE) {
            grantRepository
                    .findFirstByEmployeeIdAndTargetSystemAndEntitlementKeyAndStatusIn(
                            employee.getId(),
                            task.getTargetSystem(),
                            task.getEntitlementKey(),
                            List.of(AccessGrantStatus.ACTIVE, AccessGrantStatus.PENDING_USER)
                    )
                    .ifPresent(grant -> revokeGrant(grant, now));
            return;
        }

        if (op == PolicyActionType.KICK) {
            List<AccessGrant> systemGrants = grantRepository.findAllByEmployeeIdAndTargetSystemAndStatusIn(
                    employee.getId(),
                    task.getTargetSystem(),
                    List.of(AccessGrantStatus.ACTIVE, AccessGrantStatus.PENDING_USER)
            );
            for (AccessGrant grant : systemGrants) {
                revokeGrant(grant, now);
            }
        }
    }

    private void revokeGrant(AccessGrant grant, Instant now) {
        grant.setStatus(AccessGrantStatus.REVOKED);
        grant.setRevokedAt(now);
        AccessGrant saved = grantRepository.save(grant);
        auditService.record(
                "SYSTEM",
                "GRANT_REVOKED",
                "ACCESS_GRANT",
                String.valueOf(saved.getId()),
                Map.of(
                        "employeeId", saved.getEmployee().getId(),
                        "targetSystem", saved.getTargetSystem().name(),
                        "entitlementKey", saved.getEntitlementKey()
                )
        );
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
