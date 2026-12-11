package com.ulo.auth;

import com.ulo.audit.AuditService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Login and current user endpoints")
public class AuthController {

    private final AuthService authService;
    private final JwtService jwtService;
    private final TokenRevocationService tokenRevocationService;
    private final AuditService auditService;

    public AuthController(AuthService authService,
                          JwtService jwtService,
                          TokenRevocationService tokenRevocationService,
                          AuditService auditService) {
        this.authService = authService;
        this.jwtService = jwtService;
        this.tokenRevocationService = tokenRevocationService;
        this.auditService = auditService;
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate with email and password to obtain a JWT")
    public LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        String clientIp = extractClientIp(httpRequest);
        return authService.login(request, clientIp);
    }

    @GetMapping("/me")
    @Operation(summary = "Get the currently authenticated user profile")
    public UserSummaryDto me(@AuthenticationPrincipal UserPrincipal principal) {
        return UserSummaryDto.from(principal);
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke the current JWT until its natural expiration")
    public ResponseEntity<Void> logout(
            @AuthenticationPrincipal UserPrincipal principal,
            HttpServletRequest request
    ) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring("Bearer ".length()).trim();
            if (!token.isEmpty()) {
                try {
                    Claims claims = jwtService.parseAndValidate(token);
                    tokenRevocationService.revoke(
                            claims.getId(),
                            claims.getExpiration() != null ? claims.getExpiration().toInstant() : null
                    );
                } catch (JwtException | IllegalArgumentException ignored) {
                    // Token is already invalid or expired; client session still clears cleanly.
                }
            }
        }
        if (principal != null) {
            auditService.record(
                    principal.email(),
                    "AUTH_LOGOUT",
                    "USER",
                    String.valueOf(principal.id()),
                    Map.of("role", principal.role().name())
            );
        }
        return ResponseEntity.noContent().build();
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }
}
