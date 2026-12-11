package com.ulo.residue;

import com.ulo.audit.AuditService;
import com.ulo.auth.UserPrincipal;
import com.ulo.common.exception.ResourceNotFoundException;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeStatus;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.users.Role;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class ResidueService {

    private final ResidueFindingRepository residueFindingRepository;
    private final AccessGrantRepository accessGrantRepository;
    private final AuditService auditService;

    public ResidueService(
            ResidueFindingRepository residueFindingRepository,
            AccessGrantRepository accessGrantRepository,
            AuditService auditService
    ) {
        this.residueFindingRepository = residueFindingRepository;
        this.accessGrantRepository = accessGrantRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<ResidueFindingResponse> listFindings(UserPrincipal principal) {
        List<ResidueFinding> rows = principal.role() == Role.HR_ADMIN
                ? residueFindingRepository.findAllByOrderByDetectedAtDesc()
                : residueFindingRepository.findByEmployeeManagerIdOrderByDetectedAtDesc(principal.id());
        return rows.stream().map(ResidueFindingResponse::from).toList();
    }

    @Transactional
    public List<ResidueFindingResponse> scanForResidue(UserPrincipal principal) {
        return scanForResidueInternal(principal.email());
    }

    @Transactional
    public List<ResidueFindingResponse> scanForResidueInternal(String actor) {
        LocalDate today = LocalDate.now();
        List<AccessGrant> activeGrants = accessGrantRepository.findAllByStatusOrderByGrantedAtDesc(AccessGrantStatus.ACTIVE);
        List<ResidueFinding> created = new ArrayList<>();

        for (AccessGrant grant : activeGrants) {
            Employee emp = grant.getEmployee();
            boolean shouldBeRevoked = emp.getStatus() == EmployeeStatus.REVOKED
                    || emp.getStatus() == EmployeeStatus.AUTO_REVOKING
                    || (emp.getEndDate() != null && emp.getEndDate().isBefore(today));
            if (!shouldBeRevoked) {
                continue;
            }
            boolean alreadyOpen = residueFindingRepository.existsByEmployeeIdAndTargetSystemAndEntitlementKeyAndStatus(
                    emp.getId(), grant.getTargetSystem(), grant.getEntitlementKey(), "OPEN"
            );
            if (alreadyOpen) {
                continue;
            }

            ResidueFinding finding = new ResidueFinding();
            finding.setEmployee(emp);
            finding.setTargetSystem(grant.getTargetSystem());
            finding.setExternalAccountId(
                    grant.getExternalAccountId() != null ? grant.getExternalAccountId() : "grant:" + grant.getId()
            );
            finding.setEntitlementKey(grant.getEntitlementKey());
            finding.setSeverity(emp.getStatus() == EmployeeStatus.REVOKED ? "CRITICAL" : "HIGH");
            finding.setStatus("OPEN");
            finding.setVerificationStatus(
                    (grant.getTargetSystem() == com.ulo.policies.PolicyApp.GITHUB
                            || grant.getTargetSystem() == com.ulo.policies.PolicyApp.DISCORD)
                            ? "RESIDUAL_ACCESS"
                            : "UNSUPPORTED"
            );
            created.add(residueFindingRepository.save(finding));
        }

        auditService.record(
                actor,
                "RESIDUE_SCAN_COMPLETED",
                "ResidueFinding",
                "scan",
                Map.of("newFindings", created.size(), "activeGrantsChecked", activeGrants.size())
        );

        return created.stream().map(ResidueFindingResponse::from).toList();
    }

    @Transactional
    public ResidueFindingResponse resolveFinding(Long id, UserPrincipal principal) {
        ResidueFinding finding = residueFindingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Residue finding not found"));

        if (!"RESOLVED".equals(finding.getStatus())) {
            finding.setStatus("RESOLVED");
            finding.setResolvedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
            finding = residueFindingRepository.save(finding);

            auditService.record(
                    principal.email(),
                    "RESIDUE_RESOLVED",
                    "ResidueFinding",
                    String.valueOf(finding.getId()),
                    Map.of("targetSystem", finding.getTargetSystem().name(), "entitlementKey", finding.getEntitlementKey())
            );
        }
        return ResidueFindingResponse.from(finding);
    }
}
