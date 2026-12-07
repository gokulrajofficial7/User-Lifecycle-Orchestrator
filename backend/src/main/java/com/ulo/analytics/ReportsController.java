package com.ulo.analytics;

import com.ulo.approvals.ApprovalRequest;
import com.ulo.approvals.ApprovalRequestRepository;
import com.ulo.auth.UserPrincipal;
import com.ulo.connectors.ConnectorRouter;
import com.ulo.connectors.SystemConnector;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.policies.PolicyApp;
import com.ulo.provisioning.ProvisioningTask;
import com.ulo.provisioning.ProvisioningTaskRepository;
import com.ulo.residue.ResidueFindingRepository;
import com.ulo.users.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/reports")
@Tag(name = "Reports", description = "Database-backed operational lifecycle summaries")
@PreAuthorize("hasAnyRole('HR_ADMIN', 'MANAGER')")
public class ReportsController {

    private final EmployeeRepository employeeRepository;
    private final ApprovalRequestRepository approvalRequestRepository;
    private final AccessGrantRepository accessGrantRepository;
    private final ProvisioningTaskRepository provisioningTaskRepository;
    private final ResidueFindingRepository residueFindingRepository;
    private final ConnectorRouter connectorRouter;

    public ReportsController(
            EmployeeRepository employeeRepository,
            ApprovalRequestRepository approvalRequestRepository,
            AccessGrantRepository accessGrantRepository,
            ProvisioningTaskRepository provisioningTaskRepository,
            ResidueFindingRepository residueFindingRepository,
            ConnectorRouter connectorRouter
    ) {
        this.employeeRepository = employeeRepository;
        this.approvalRequestRepository = approvalRequestRepository;
        this.accessGrantRepository = accessGrantRepository;
        this.provisioningTaskRepository = provisioningTaskRepository;
        this.residueFindingRepository = residueFindingRepository;
        this.connectorRouter = connectorRouter;
    }

    @GetMapping("/summary")
    @Transactional(readOnly = true)
    @Operation(summary = "Compute live lifecycle compliance summary from persisted MySQL records")
    public ReportSummaryResponse summary(@AuthenticationPrincipal UserPrincipal principal) {
        boolean isAdmin = principal.role() == Role.HR_ADMIN;

        List<Employee> employees = isAdmin
                ? employeeRepository.findAll()
                : employeeRepository.findAll().stream()
                        .filter(e -> e.getManager() != null && e.getManager().getId().equals(principal.id()))
                        .toList();

        List<ApprovalRequest> approvals = isAdmin
                ? approvalRequestRepository.findAll()
                : approvalRequestRepository.findByEmployeeManagerIdOrderByCreatedAtDesc(principal.id());

        List<AccessGrant> grants = isAdmin
                ? accessGrantRepository.findAll()
                : accessGrantRepository.findByEmployeeManagerIdOrderByGrantedAtDesc(principal.id());

        List<ProvisioningTask> tasks = isAdmin
                ? provisioningTaskRepository.findAll()
                : provisioningTaskRepository.findByEmployeeManagerIdOrderByCreatedAtDesc(principal.id());

        long openResidue = isAdmin
                ? residueFindingRepository.countByStatus("OPEN")
                : residueFindingRepository.findByEmployeeManagerIdOrderByDetectedAtDesc(principal.id())
                        .stream().filter(f -> "OPEN".equals(f.getStatus())).count();

        long configured = 0;
        long simulated = 0;
        for (PolicyApp app : PolicyApp.values()) {
            SystemConnector connector = connectorRouter.getConnector(app);
            if (connector != null && connector.isConfigured()) {
                configured++;
            } else if (connectorRouter.isSimulatedMode()) {
                simulated++;
            }
        }

        Map<String, Long> employeesByStatus = employees.stream()
                .collect(Collectors.groupingBy(e -> e.getStatus().name(), TreeMap::new, Collectors.counting()));
        Map<String, Long> employeesByDepartment = employees.stream()
                .collect(Collectors.groupingBy(Employee::getDepartment, TreeMap::new, Collectors.counting()));
        Map<String, Long> approvalsByStatus = approvals.stream()
                .collect(Collectors.groupingBy(a -> a.getStatus().name(), TreeMap::new, Collectors.counting()));
        Map<String, Long> grantsByStatus = grants.stream()
                .collect(Collectors.groupingBy(g -> g.getStatus().name(), TreeMap::new, Collectors.counting()));
        Map<String, Long> tasksByStatus = tasks.stream()
                .collect(Collectors.groupingBy(t -> t.getStatus().name(), TreeMap::new, Collectors.counting()));

        return new ReportSummaryResponse(
                employees.size(),
                employeesByStatus,
                employeesByDepartment,
                approvals.size(),
                approvalsByStatus,
                grants.size(),
                grantsByStatus,
                tasks.size(),
                tasksByStatus,
                openResidue,
                configured,
                simulated,
                Instant.now()
        );
    }
}
