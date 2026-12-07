package com.ulo.search;

import com.ulo.auth.UserPrincipal;
import com.ulo.common.security.ApiRateLimiter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/search")
@PreAuthorize("hasAnyRole('HR_ADMIN', 'MANAGER')")
@Tag(name = "Global Search", description = "Unified RBAC-enforced search across people, policies, and tasks")
public class GlobalSearchController {

    private final GlobalSearchService searchService;
    private final ApiRateLimiter apiRateLimiter;

    public GlobalSearchController(GlobalSearchService searchService, ApiRateLimiter apiRateLimiter) {
        this.searchService = searchService;
        this.apiRateLimiter = apiRateLimiter;
    }

    @GetMapping
    @Operation(summary = "Search people, policies, and provisioning tasks within caller permissions")
    public GlobalSearchResponse search(
            @RequestParam(name = "q", required = false, defaultValue = "") String query,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        apiRateLimiter.checkAndConsume("global-search:" + principal.id(), 60, 60);
        return searchService.search(query, principal);
    }
}
