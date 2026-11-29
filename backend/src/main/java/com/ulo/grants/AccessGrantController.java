package com.ulo.grants;

import com.ulo.auth.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/grants")
@Tag(name = "Access Grants", description = "Verified access grants and revocation tracking")
@PreAuthorize("hasAnyRole('HR_ADMIN', 'MANAGER')")
public class AccessGrantController {

    private final AccessGrantService accessGrantService;

    public AccessGrantController(AccessGrantService accessGrantService) {
        this.accessGrantService = accessGrantService;
    }

    @GetMapping
    @Operation(summary = "List access grants scoped by role")
    public List<AccessGrantResponse> listGrants(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) AccessGrantStatus status,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return accessGrantService.listGrants(employeeId, status, principal);
    }
}
