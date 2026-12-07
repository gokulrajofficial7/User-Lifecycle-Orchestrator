package com.ulo.employeeportal;

import com.ulo.approvals.ApprovalResponse;
import com.ulo.employees.EmployeeResponse;
import com.ulo.grants.AccessGrantResponse;

import java.util.List;

public record EmployeePortalDashboardResponse(
        EmployeeResponse profile,
        int activeGrantsCount,
        int pendingRequestsCount,
        long unreadNotificationsCount,
        List<AccessGrantResponse> recentGrants,
        List<ApprovalResponse> recentRequests,
        List<EmployeeActivityItemResponse> recentActivity
) {
}
