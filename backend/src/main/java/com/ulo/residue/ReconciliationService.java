package com.ulo.residue;

import com.ulo.audit.AuditService;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmployeeStatusService;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.provisioning.ProvisioningService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * Scheduled & on-demand reconciliation engine that recovers expired worker leases,
 * recomputes stuck lifecycle statuses, checks pending grants, and triggers residue scans.
 */
@Service
public class ReconciliationService {

    private final ProvisioningService provisioningService;
    private final EmployeeRepository employeeRepository;
    private final EmployeeStatusService employeeStatusService;
    private final AccessGrantRepository accessGrantRepository;
    private final ResidueService residueService;
    private final ReconciliationRunRepository reconciliationRunRepository;
    private final AuditService auditService;

    public ReconciliationService(ProvisioningService provisioningService,
                                 EmployeeRepository employeeRepository,
                                 EmployeeStatusService employeeStatusService,
                                 AccessGrantRepository accessGrantRepository,
                                 ResidueService residueService,
                                 ReconciliationRunRepository reconciliationRunRepository,
                                 AuditService auditService) {
        this.provisioningService = provisioningService;
        this.employeeRepository = employeeRepository;
        this.employeeStatusService = employeeStatusService;
        this.accessGrantRepository = accessGrantRepository;
        this.residueService = residueService;
        this.reconciliationRunRepository = reconciliationRunRepository;
        this.auditService = auditService;
    }

    @Transactional
    public ReconciliationRun runReconciliation(String runType, String actor) {
        Instant startedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        int recovered = provisioningService.recoverExpiredLeases(50, actor);

        List<Employee> revoking = employeeRepository.findAll().stream()
                .filter(e -> e.getStatus() == EmployeeStatus.AUTO_REVOKING
                        || e.getStatus() == EmployeeStatus.SCHEDULED_REVOCATION
                        || e.getStatus() == EmployeeStatus.PROVISIONING)
                .toList();
        int finalized = 0;
        for (Employee emp : revoking) {
            EmployeeStatus before = emp.getStatus();
            Employee updated = employeeStatusService.recomputeStatus(emp, actor);
            if (updated.getStatus() != before) {
                finalized++;
            }
        }

        List<AccessGrant> pendingGrants = accessGrantRepository.findAllByStatusOrderByGrantedAtDesc(AccessGrantStatus.PENDING_USER);
        List<ResidueFindingResponse> newFindings = residueService.scanForResidueInternal(actor);

        Instant completedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        ReconciliationRun run = new ReconciliationRun();
        run.setRunType(runType);
        run.setExpiredLeasesRecovered(recovered);
        run.setPendingGrantsChecked(pendingGrants.size());
        run.setEmployeesFinalized(finalized);
        run.setResidueFindingsCreated(newFindings.size());
        run.setIncompleteScans(0);
        run.setSummary("Recovered " + recovered + " expired lease(s), finalized " + finalized
                + " employee(s), detected " + newFindings.size() + " new residue finding(s).");
        run.setStartedAt(startedAt);
        run.setCompletedAt(completedAt);
        ReconciliationRun saved = reconciliationRunRepository.save(run);

        auditService.record(
                actor,
                "RECONCILIATION_RUN_COMPLETED",
                "RECONCILIATION_RUN",
                String.valueOf(saved.getId()),
                Map.of(
                        "runType", runType,
                        "expiredLeasesRecovered", recovered,
                        "employeesFinalized", finalized,
                        "residueFindingsCreated", newFindings.size()
                )
        );
        return saved;
    }

    @Transactional(readOnly = true)
    public List<ReconciliationRun> listRecentRuns() {
        return reconciliationRunRepository.findTop20ByOrderByCompletedAtDesc();
    }
}
