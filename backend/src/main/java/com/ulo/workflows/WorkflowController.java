package com.ulo.workflows;

import com.ulo.approvals.ApprovalRequest;
import com.ulo.approvals.ApprovalRequestRepository;
import com.ulo.auth.UserPrincipal;
import com.ulo.provisioning.ProvisioningTask;
import com.ulo.provisioning.ProvisioningTaskRepository;
import com.ulo.provisioning.ProvisioningTaskStatus;
import com.ulo.users.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/workflows")
@Tag(name = "Workflows", description = "Lifecycle workflow execution history from persisted approvals and tasks")
@PreAuthorize("hasAnyRole('HR_ADMIN', 'MANAGER')")
public class WorkflowController {

    private final ApprovalRequestRepository approvalRequestRepository;
    private final ProvisioningTaskRepository provisioningTaskRepository;

    public WorkflowController(
            ApprovalRequestRepository approvalRequestRepository,
            ProvisioningTaskRepository provisioningTaskRepository
    ) {
        this.approvalRequestRepository = approvalRequestRepository;
        this.provisioningTaskRepository = provisioningTaskRepository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "List lifecycle workflows scoped by role")
    public List<WorkflowSummaryResponse> listWorkflows(@AuthenticationPrincipal UserPrincipal principal) {
        List<ApprovalRequest> requests = principal.role() == Role.HR_ADMIN
                ? approvalRequestRepository.findAllByOrderByCreatedAtDesc()
                : approvalRequestRepository.findByEmployeeManagerIdOrderByCreatedAtDesc(principal.id());

        List<ProvisioningTask> allTasks = principal.role() == Role.HR_ADMIN
                ? provisioningTaskRepository.findAllByOrderByCreatedAtDesc()
                : provisioningTaskRepository.findByEmployeeManagerIdOrderByCreatedAtDesc(principal.id());

        Map<Long, List<ProvisioningTask>> tasksByEmployee = allTasks.stream()
                .collect(Collectors.groupingBy(t -> t.getEmployee().getId()));

        return requests.stream().map(req -> {
            var emp = req.getEmployee();
            List<ProvisioningTask> matchedTasks = tasksByEmployee
                    .getOrDefault(emp.getId(), List.of())
                    .stream()
                    .filter(t -> (t.getApprovalRequest() != null && t.getApprovalRequest().getId().equals(req.getId()))
                            || (t.getPlanVersion() != null && t.getPlanVersion().equals(req.getPlanVersion())))
                    .toList();

            int done = (int) matchedTasks.stream().filter(t -> t.getStatus() == ProvisioningTaskStatus.DONE).count();
            int pending = (int) matchedTasks.stream()
                    .filter(t -> t.getStatus() == ProvisioningTaskStatus.PENDING || t.getStatus() == ProvisioningTaskStatus.RUNNING)
                    .count();
            int failed = (int) matchedTasks.stream()
                    .filter(t -> t.getStatus() == ProvisioningTaskStatus.DEAD || t.getStatus() == ProvisioningTaskStatus.FAILED_RETRYING)
                    .count();

            return new WorkflowSummaryResponse(
                    req.getId(),
                    emp.getId(),
                    emp.getEmployeeCode(),
                    emp.getName(),
                    emp.getDepartment(),
                    req.getLifecycleAction(),
                    emp.getStatus(),
                    req.getStatus(),
                    req.getPlanVersion(),
                    matchedTasks.size(),
                    done,
                    pending,
                    failed,
                    req.getCreatedAt(),
                    req.getDecidedAt()
            );
        }).toList();
    }
}
