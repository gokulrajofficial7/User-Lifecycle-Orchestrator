package com.ulo.users;

import com.ulo.auth.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/users/managers")
@Tag(name = "Managers", description = "HR_ADMIN-only manager account management")
@PreAuthorize("hasRole('HR_ADMIN')")
public class ManagerController {

    private final ManagerService managerService;

    public ManagerController(ManagerService managerService) {
        this.managerService = managerService;
    }

    @GetMapping
    @Operation(summary = "List all MANAGER accounts")
    public List<ManagerResponse> listManagers() {
        return managerService.listManagers();
    }

    @PostMapping
    @Operation(summary = "Create a new MANAGER account")
    public ResponseEntity<ManagerResponse> createManager(
            @Valid @RequestBody ManagerCreateRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        ManagerResponse created = managerService.createManager(request, principal);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
}
