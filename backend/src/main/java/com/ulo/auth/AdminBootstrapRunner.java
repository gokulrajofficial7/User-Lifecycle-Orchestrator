package com.ulo.auth;

import com.ulo.audit.AuditService;
import com.ulo.common.config.BootstrapProperties;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Map;

/**
 * Bootstraps the initial HR_ADMIN user from environment variables on first run.
 * Idempotent: skips if an HR_ADMIN already exists. Never uses a default password.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final BootstrapProperties bootstrapProperties;
    private final AuditService auditService;
    private final Environment environment;

    public AdminBootstrapRunner(UserRepository userRepository,
                                PasswordEncoder passwordEncoder,
                                BootstrapProperties bootstrapProperties,
                                AuditService auditService,
                                Environment environment) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.bootstrapProperties = bootstrapProperties;
        this.auditService = auditService;
        this.environment = environment;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.existsByRole(Role.HR_ADMIN)) {
            return;
        }

        String email = bootstrapProperties.getEmail();
        String password = bootstrapProperties.getPassword();
        String name = bootstrapProperties.getName();

        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            if (environment.acceptsProfiles(Profiles.of("prod"))) {
                throw new IllegalStateException(
                        "BOOTSTRAP_ADMIN_EMAIL and BOOTSTRAP_ADMIN_PASSWORD must be set when no HR_ADMIN exists in production");
            }
            log.warn("No HR_ADMIN user exists and BOOTSTRAP_ADMIN_EMAIL/PASSWORD are not configured; skipping admin bootstrap.");
            return;
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        String resolvedName = (name != null && !name.isBlank()) ? name.trim() : "System Administrator";

        User admin = new User();
        admin.setEmail(normalizedEmail);
        admin.setName(resolvedName);
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setRole(Role.HR_ADMIN);
        admin.setActive(true);

        User saved = userRepository.save(admin);
        auditService.record(
                "SYSTEM",
                "BOOTSTRAP_ADMIN_CREATED",
                "USER",
                String.valueOf(saved.getId()),
                Map.of("email", saved.getEmail(), "role", saved.getRole().name())
        );

        log.info("Bootstrapped initial HR_ADMIN user: {}", saved.getEmail());
    }
}
