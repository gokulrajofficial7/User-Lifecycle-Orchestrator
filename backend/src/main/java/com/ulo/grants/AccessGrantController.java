package com.ulo.grants;

import com.ulo.auth.UserPrincipal;
import com.ulo.users.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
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

    @GetMapping("/catalog")
    @Operation(summary = "List available application resources from enabled policies")
    public List<CatalogResourceResponse> getCatalog() {
        return accessGrantService.getCatalog();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Directly grant access to an employee within authorized scope")
    public DirectGrantResponse directGrant(
            @Valid @RequestBody DirectGrantRequest payload,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return accessGrantService.initiateDirectGrant(payload, principal);
    }

    @PostMapping("/{grantId}/revoke")
    @Operation(summary = "Initiate revocation of a specific access grant by authorized Manager or HR_ADMIN")
    public AccessGrantResponse revokeGrant(
            @PathVariable Long grantId,
            @Valid @RequestBody(required = false) RevokeGrantRequest payload,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        RevocationInitiatorType initiatorType = principal.role() == Role.HR_ADMIN
                ? RevocationInitiatorType.HR_ADMIN_INITIATED_REVOCATION
                : RevocationInitiatorType.MANAGER_INITIATED_REVOCATION;
        return accessGrantService.initiateGrantRevocation(
                grantId,
                initiatorType,
                principal,
                payload != null ? payload.reason() : null
        );
    }
}
