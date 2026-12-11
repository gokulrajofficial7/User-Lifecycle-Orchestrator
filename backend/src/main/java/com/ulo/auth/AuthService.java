package com.ulo.auth;

import com.ulo.audit.AuditService;
import com.ulo.common.exception.ForbiddenException;
import com.ulo.users.AccountSecurityStatus;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Map;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginRateLimiter loginRateLimiter;
    private final AuditService auditService;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       LoginRateLimiter loginRateLimiter,
                       AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.loginRateLimiter = loginRateLimiter;
        this.auditService = auditService;
    }

    @Transactional
    public LoginResponse login(LoginRequest request, String clientIp) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        String rateLimitKey = clientIp + ":" + normalizedEmail;

        try {
            loginRateLimiter.checkAllowed(rateLimitKey);
        } catch (RuntimeException ex) {
            auditService.recordInNewTransaction(
                    normalizedEmail,
                    "AUTH_LOGIN_RATE_LIMITED",
                    "USER",
                    "0",
                    Map.of("email", normalizedEmail, "ip", clientIp)
            );
            throw ex;
        }

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail).orElse(null);
        if (user == null || !user.isActive() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            loginRateLimiter.recordFailure(rateLimitKey);
            auditService.recordInNewTransaction(
                    normalizedEmail,
                    "AUTH_LOGIN_FAILED",
                    "USER",
                    user != null ? String.valueOf(user.getId()) : "0",
                    Map.of("email", normalizedEmail, "ip", clientIp, "reason", "invalid_credentials")
            );
            throw new BadCredentialsException("Invalid credentials");
        }

        if (user.getAccountSecurityStatus() == AccountSecurityStatus.SUSPENDED) {
            auditService.recordInNewTransaction(
                    normalizedEmail,
                    "AUTH_LOGIN_BLOCKED_SUSPENDED",
                    "USER",
                    String.valueOf(user.getId()),
                    Map.of("email", normalizedEmail, "ip", clientIp, "reason", "account_suspended")
            );
            throw new ForbiddenException("This account is suspended. Contact an HR Administrator.");
        }

        loginRateLimiter.reset(rateLimitKey);
        String token = jwtService.generateToken(user);

        auditService.record(
                user.getEmail(),
                "AUTH_LOGIN_SUCCESS",
                "USER",
                String.valueOf(user.getId()),
                Map.of("email", user.getEmail(), "role", user.getRole().name(), "ip", clientIp)
        );

        return new LoginResponse(
                token,
                "Bearer",
                jwtService.getExpirationSeconds(),
                UserSummaryDto.from(user)
        );
    }
}
