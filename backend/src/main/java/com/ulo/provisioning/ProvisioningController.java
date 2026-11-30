package com.ulo.provisioning;

import com.ulo.auth.UserPrincipal;
import com.ulo.common.security.ApiRateLimiter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/provisioning")
@Tag(name = "Provisioning", description = "Provisioning task queue and execution controls")
public class ProvisioningController {

    private final ProvisioningService provisioningService;
    private final ApiRateLimiter apiRateLimiter;

    public ProvisioningController(ProvisioningService provisioningService, ApiRateLimiter apiRateLimiter) {
        this.provisioningService = provisioningService;
        this.apiRateLimiter = apiRateLimiter;
    }

    @GetMapping("/tasks")
    @PreAuthorize("hasAnyRole('HR_ADMIN', 'MANAGER')")
    @Operation(summary = "List provisioning tasks scoped by role")
    public List<ProvisioningTaskResponse> listTasks(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) ProvisioningTaskStatus status,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return provisioningService.listTasks(employeeId, status, principal);
    }

    @PostMapping("/tasks/{id}/retry")
    @PreAuthorize("hasAnyRole('HR_ADMIN', 'MANAGER')")
    @Operation(summary = "Retry a FAILED_RETRYING or DEAD provisioning task")
    public ProvisioningTaskResponse retryTask(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        apiRateLimiter.checkAndConsume("prov-retry:" + principal.id(), 20, 60);
        return provisioningService.retryTask(id, principal);
    }

    @PostMapping("/tasks/{id}/cancel")
    @PreAuthorize("hasAnyRole('HR_ADMIN', 'MANAGER')")
    @Operation(summary = "Cancel a PENDING or FAILED_RETRYING provisioning task")
    public ProvisioningTaskResponse cancelTask(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return provisioningService.cancelTask(id, principal);
    }

    @PostMapping("/run-due")
    @PreAuthorize("hasRole('HR_ADMIN')")
    @Operation(summary = "Claim and execute due provisioning tasks")
    public Map<String, Integer> runDue(
            @RequestParam(defaultValue = "20") int batchSize,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        int processed = provisioningService.runDueTasks(batchSize, principal.email());
        return Map.of("processed", processed);
    }
}
