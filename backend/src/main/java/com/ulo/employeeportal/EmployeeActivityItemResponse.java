package com.ulo.employeeportal;

import java.time.Instant;

public record EmployeeActivityItemResponse(
        String id,
        String kind,
        String title,
        String detail,
        String status,
        Instant timestamp
) {
}
