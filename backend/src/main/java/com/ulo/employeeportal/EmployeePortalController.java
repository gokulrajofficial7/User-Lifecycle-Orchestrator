package com.ulo.employeeportal;

import com.ulo.approvals.ApprovalResponse;
import com.ulo.employees.EmployeeResponse;
import com.ulo.grants.AccessGrantResponse;
import com.ulo.grants.CatalogResourceResponse;
import com.ulo.grants.RevokeGrantRequest;
import com.ulo.auth.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/employee-portal")
@PreAuthorize("hasRole('EMPLOYEE')")
public class EmployeePortalController {

    private final EmployeePortalService employeePortalService;

    public EmployeePortalController(EmployeePortalService employeePortalService) {
        this.employeePortalService = employeePortalService;
    }

    @GetMapping("/me")
    public EmployeeResponse getProfile(@AuthenticationPrincipal UserPrincipal principal) {
        return employeePortalService.getProfile(principal);
    }

    @GetMapping("/dashboard")
    public EmployeePortalDashboardResponse getDashboard(@AuthenticationPrincipal UserPrincipal principal) {
        return employeePortalService.getDashboard(principal);
    }

    @GetMapping("/catalog")
    public List<CatalogResourceResponse> getCatalog() {
        return employeePortalService.getCatalog();
    }

    @GetMapping("/access")
    public List<AccessGrantResponse> getAccess(@AuthenticationPrincipal UserPrincipal principal) {
        return employeePortalService.getAccessGrants(principal);
    }

    @GetMapping("/requests")
    public List<ApprovalResponse> getRequests(@AuthenticationPrincipal UserPrincipal principal) {
        return employeePortalService.getAccessRequests(principal);
    }

    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.CREATED)
    public ApprovalResponse submitRequest(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody EmployeeAccessRequestPayload payload
    ) {
        return employeePortalService.submitAccessRequest(principal, payload);
    }

    @PostMapping("/requests/{requestId}/withdraw")
    public ApprovalResponse withdrawRequest(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long requestId
    ) {
        return employeePortalService.withdrawRequest(principal, requestId);
    }

    @PostMapping("/requests/{requestId}/decline")
    public ApprovalResponse declineRequest(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long requestId
    ) {
        return employeePortalService.declineApprovedRequest(principal, requestId);
    }

    @PostMapping("/access/{grantId}/remove")
    public AccessGrantResponse requestAccessRemoval(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long grantId,
            @Valid @RequestBody(required = false) RevokeGrantRequest payload
    ) {
        return employeePortalService.requestAccessRemoval(principal, grantId, payload);
    }

    @GetMapping("/activity")
    public List<EmployeeActivityItemResponse> getActivity(@AuthenticationPrincipal UserPrincipal principal) {
        return employeePortalService.getActivity(principal);
    }
}
