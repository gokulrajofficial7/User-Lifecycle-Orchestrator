package com.ulo.residue;

import com.ulo.auth.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/residue")
@Tag(name = "Residue Findings", description = "Post-offboarding orphaned access detection and resolution")
public class ResidueController {

    private final ResidueService residueService;
    private final ReconciliationService reconciliationService;

    public ResidueController(ResidueService residueService, ReconciliationService reconciliationService) {
        this.residueService = residueService;
        this.reconciliationService = reconciliationService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('HR_ADMIN', 'MANAGER')")
    @Operation(summary = "List residue findings scoped by role")
    public List<ResidueFindingResponse> listFindings(@AuthenticationPrincipal UserPrincipal principal) {
        return residueService.listFindings(principal);
    }

    @PostMapping("/scan")
    @PreAuthorize("hasRole('HR_ADMIN')")
    @Operation(summary = "Scan active grants against offboarded/expired employees (HR_ADMIN only)")
    public List<ResidueFindingResponse> scan(@AuthenticationPrincipal UserPrincipal principal) {
        return residueService.scanForResidue(principal);
    }

    @PostMapping("/{id}/resolve")
    @PreAuthorize("hasRole('HR_ADMIN')")
    @Operation(summary = "Mark a residue finding as resolved (HR_ADMIN only)")
    public ResidueFindingResponse resolve(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return residueService.resolveFinding(id, principal);
    }

    @PostMapping("/reconcile")
    @PreAuthorize("hasRole('HR_ADMIN')")
    @Operation(summary = "Run lease recovery, status finalization, and residue reconciliation (HR_ADMIN only)")
    public ReconciliationRun triggerReconciliation(@AuthenticationPrincipal UserPrincipal principal) {
        return reconciliationService.runReconciliation("MANUAL", principal.email());
    }

    @GetMapping("/reconcile")
    @PreAuthorize("hasRole('HR_ADMIN')")
    @Operation(summary = "List recent reconciliation runs (HR_ADMIN only)")
    public List<ReconciliationRun> listReconciliationRuns() {
        return reconciliationService.listRecentRuns();
    }
}
