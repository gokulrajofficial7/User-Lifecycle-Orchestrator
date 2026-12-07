package com.ulo.search;

import java.util.List;

public record GlobalSearchResponse(
        String query,
        List<PersonSearchItem> people,
        List<PolicySearchItem> policies,
        List<TaskSearchItem> tasks,
        List<ApprovalSearchItem> approvals,
        int totalCount
) {
    public record PersonSearchItem(
            Long id,
            String employeeCode,
            String name,
            String email,
            String department,
            String jobRole,
            String status
    ) {}

    public record PolicySearchItem(
            Long id,
            String name,
            String trigger,
            String targetSystem,
            String entitlementKey,
            boolean enabled
    ) {}

    public record TaskSearchItem(
            Long id,
            Long employeeId,
            String employeeName,
            String targetSystem,
            String operation,
            String entitlementKey,
            String status
    ) {}

    public record ApprovalSearchItem(
            Long id,
            Long employeeId,
            String employeeName,
            String lifecycleAction,
            String status
    ) {}
}
