package com.ulo.audit;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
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
}
