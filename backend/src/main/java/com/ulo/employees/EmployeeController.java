package com.ulo.employees;

import com.ulo.approvals.ApprovalService;
import com.ulo.approvals.LifecycleTriggerRequest;
import com.ulo.approvals.LifecycleTriggerResponse;
import com.ulo.auth.UserPrincipal;
import com.ulo.common.dto.PagedResponse;
import com.ulo.common.security.ApiRateLimiter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/employees")
@Tag(name = "Employees", description = "Employee lifecycle subject management")
@PreAuthorize("hasAnyRole('HR_ADMIN', 'MANAGER')")
public class EmployeeController {

    private final EmployeeService employeeService;
    private final ApprovalService approvalService;
    private final AccountSecurityService accountSecurityService;
    private final ApiRateLimiter apiRateLimiter;

    public EmployeeController(EmployeeService employeeService,
                              ApprovalService approvalService,
                              AccountSecurityService accountSecurityService,
                              ApiRateLimiter apiRateLimiter) {
        this.employeeService = employeeService;
        this.approvalService = approvalService;
        this.accountSecurityService = accountSecurityService;
        this.apiRateLimiter = apiRateLimiter;
    }

    @GetMapping
    @Operation(summary = "List employees with pagination and filtering")
    public PagedResponse<EmployeeResponse> listEmployees(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) EmployeeStatus status,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) EmploymentType employmentType,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) Long managerId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        if (search != null && !search.isBlank()) {
            apiRateLimiter.checkAndConsume("emp-search:" + principal.id(), 60, 60);
        }
        int clampedSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampedSize, Sort.by(Sort.Direction.DESC, "id"));
        return employeeService.listEmployees(
                search, status, department, employmentType, location, managerId, pageable, principal
        );
    }

    @PostMapping
    @Operation(summary = "Create a new employee in DRAFT status")
    public ResponseEntity<EmployeeResponse> createEmployee(
            @Valid @RequestBody EmployeeRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        EmployeeResponse created = employeeService.createEmployee(request, principal);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get an employee by ID")
    public EmployeeResponse getEmployee(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return employeeService.getEmployee(id, principal);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an employee")
    public EmployeeResponse updateEmployee(
            @PathVariable Long id,
            @Valid @RequestBody EmployeeRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return employeeService.updateEmployee(id, request, principal);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Safely delete an eligible DRAFT employee")
    public ResponseEntity<Void> deleteEmployee(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        employeeService.deleteEmployee(id, principal);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/trigger")
    @Operation(summary = "Evaluate policies and trigger a JOINER, MOVER, or LEAVER lifecycle transition")
    public LifecycleTriggerResponse triggerLifecycle(
            @PathVariable Long id,
            @Valid @RequestBody LifecycleTriggerRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        apiRateLimiter.checkAndConsume("emp-trigger:" + principal.id(), 20, 60);
        return approvalService.triggerLifecycle(id, request.trigger(), principal);
    }

    @PostMapping("/{id}/suspend")
    @PreAuthorize("hasRole('HR_ADMIN')")
    @Operation(summary = "Emergency-suspend an employee account and revoke all sessions and access")
    public EmployeeResponse suspendAccount(
            @PathVariable Long id,
            @Valid @RequestBody AccountSecurityActionRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        apiRateLimiter.checkAndConsume("emp-suspend:" + principal.id(), 20, 60);
        return accountSecurityService.suspendAccount(id, request.reason(), principal);
    }

    @PostMapping("/{id}/reactivate")
    @PreAuthorize("hasRole('HR_ADMIN')")
    @Operation(summary = "Reactivate a suspended employee account (requires fresh login)")
    public EmployeeResponse reactivateAccount(
            @PathVariable Long id,
            @Valid @RequestBody AccountSecurityActionRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        apiRateLimiter.checkAndConsume("emp-reactivate:" + principal.id(), 20, 60);
        return accountSecurityService.reactivateAccount(id, request.reason(), principal);
    }
}
