package com.ulo.analytics;

import java.time.Instant;
import java.util.Map;

public record ReportSummaryResponse(
        long totalEmployees,
        Map<String, Long> employeesByStatus,
        Map<String, Long> employeesByDepartment,
        long totalApprovals,
        Map<String, Long> approvalsByStatus,
        long totalGrants,
        Map<String, Long> grantsByStatus,
        long totalTasks,
        Map<String, Long> tasksByStatus,
        long openResidueFindings,
        long connectorsConfigured,
        long connectorsSimulated,
        Instant generatedAt
) {
}
