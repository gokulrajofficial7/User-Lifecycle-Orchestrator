package com.ulo.approvals;

import com.ulo.auth.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/approvals")
@Tag(name = "Approvals", description = "Lifecycle approval workflow management")
@PreAuthorize("hasAnyRole('HR_ADMIN', 'MANAGER')")
public class ApprovalController {

    private final ApprovalService approvalService;

    public ApprovalController(ApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @GetMapping
    @Operation(summary = "List approval requests scoped by role")
    public List<ApprovalResponse> listApprovals(
            @RequestParam(required = false) ApprovalStatus status,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return approvalService.listApprovals(status, principal);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get an approval request by ID")
    public ApprovalResponse getApproval(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return approvalService.getApproval(id, principal);
    }

    @PostMapping("/{id}/approve")
    @Operation(summary = "Approve a pending lifecycle request")
    public ApprovalResponse approve(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) ApprovalDecisionRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return approvalService.approve(id, request, principal);
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Reject a pending lifecycle request")
    public ApprovalResponse reject(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) ApprovalDecisionRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return approvalService.reject(id, request, principal);
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel a pending lifecycle request")
    public ApprovalResponse cancel(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) ApprovalDecisionRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return approvalService.cancel(id, request, principal);
    }
}
