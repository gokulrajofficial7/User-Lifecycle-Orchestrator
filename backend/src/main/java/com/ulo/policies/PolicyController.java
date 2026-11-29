package com.ulo.policies;

import com.ulo.auth.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/policies")
@Tag(name = "Policies", description = "Access policy CRUD, toggling, and dry-run simulation")
public class PolicyController {

    private final PolicyService policyService;

    public PolicyController(PolicyService policyService) {
        this.policyService = policyService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('HR_ADMIN', 'MANAGER')")
    @Operation(summary = "List all access policies ordered by priority")
    public List<PolicyResponse> listPolicies() {
        return policyService.listPolicies();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('HR_ADMIN', 'MANAGER')")
    @Operation(summary = "Get a policy by ID")
    public PolicyResponse getPolicy(@PathVariable Long id) {
        return policyService.getPolicy(id);
    }

    @PostMapping
    @PreAuthorize("hasRole('HR_ADMIN')")
    @Operation(summary = "Create a new access policy")
    public ResponseEntity<PolicyResponse> createPolicy(
            @Valid @RequestBody PolicyRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        PolicyResponse created = policyService.createPolicy(request, principal);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('HR_ADMIN')")
    @Operation(summary = "Update an existing access policy with optimistic version check")
    public PolicyResponse updatePolicy(
            @PathVariable Long id,
            @Valid @RequestBody PolicyRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return policyService.updatePolicy(id, request, principal);
    }

    @PostMapping("/{id}/toggle")
    @PreAuthorize("hasRole('HR_ADMIN')")
    @Operation(summary = "Enable or disable an access policy")
    public PolicyResponse togglePolicy(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return policyService.togglePolicy(id, principal);
    }

    @PostMapping("/simulate")
    @PreAuthorize("hasAnyRole('HR_ADMIN', 'MANAGER')")
    @Operation(summary = "Dry-run policy simulation without side effects")
    public PolicySimulationResponse simulate(@Valid @RequestBody PolicySimulationRequest request) {
        return policyService.simulate(request);
    }
}
