package com.ulo.integrations;

import com.ulo.auth.UserPrincipal;
import com.ulo.policies.PolicyApp;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
@RequestMapping("/api/v1/integrations")
@Tag(name = "Integrations", description = "HR_ADMIN-only connector configuration and health checks")
@PreAuthorize("hasRole('HR_ADMIN')")
public class IntegrationController {

    private final IntegrationService integrationService;

    public IntegrationController(IntegrationService integrationService) {
        this.integrationService = integrationService;
    }

    @GetMapping
    @Operation(summary = "List all supported system integrations")
    public List<IntegrationConfigResponse> listIntegrations() {
        return integrationService.listIntegrations();
    }

    @PutMapping("/{system}")
    @Operation(summary = "Update non-secret integration configuration")
    public IntegrationConfigResponse updateIntegration(
            @PathVariable PolicyApp system,
            @Valid @RequestBody IntegrationConfigRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return integrationService.updateIntegration(system, request, principal);
    }

    @PostMapping("/{system}/test")
    @Operation(summary = "Test connector health without returning credentials")
    public IntegrationConfigResponse testIntegration(
            @PathVariable PolicyApp system,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return integrationService.testIntegration(system, principal);
    }
}
