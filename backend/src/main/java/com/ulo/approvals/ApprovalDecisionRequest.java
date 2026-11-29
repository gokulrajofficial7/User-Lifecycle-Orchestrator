package com.ulo.approvals;

import jakarta.validation.constraints.Size;

public record ApprovalDecisionRequest(
        @Size(max = 1000, message = "Decision reason must not exceed 1000 characters")
        String reason
) {
}
