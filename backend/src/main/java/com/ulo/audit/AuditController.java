package com.ulo.audit;

import com.ulo.common.dto.PagedResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit")
@Tag(name = "Audit", description = "Tamper-evident audit log verification")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping("/verify")
    @PreAuthorize("hasRole('HR_ADMIN')")
    @Operation(summary = "Verify the integrity of the audit hash chain (HR_ADMIN only)")
    public AuditVerificationResponse verifyChain() {
        return auditService.verifyChain();
    }

    @GetMapping("/logs")
    @PreAuthorize("hasRole('HR_ADMIN')")
    @Operation(summary = "List persisted audit log entries (HR_ADMIN only)")
    public PagedResponse<AuditLogResponse> listLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String search
    ) {
        int clampedSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampedSize);
        return auditService.listLogs(action, search, pageable);
    }
}
