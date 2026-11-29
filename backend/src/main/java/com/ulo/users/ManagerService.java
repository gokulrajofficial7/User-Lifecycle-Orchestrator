package com.ulo.users;

import com.ulo.audit.AuditService;
import com.ulo.auth.UserPrincipal;
import com.ulo.common.exception.ConflictException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ManagerService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public ManagerService(UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<ManagerResponse> listManagers() {
        return userRepository.findAllByRoleOrderByNameAsc(Role.MANAGER)
                .stream()
                .map(ManagerResponse::from)
                .toList();
    }

    @Transactional
    public ManagerResponse createManager(ManagerCreateRequest request, UserPrincipal principal) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("A user with this email already exists");
        }

        User manager = new User();
        manager.setName(request.name().trim());
        manager.setEmail(normalizedEmail);
        manager.setPasswordHash(passwordEncoder.encode(request.initialPassword()));
        manager.setRole(Role.MANAGER);
        manager.setActive(true);

        User saved = userRepository.save(manager);

        Map<String, Object> auditPayload = new LinkedHashMap<>();
        auditPayload.put("userId", saved.getId());
        auditPayload.put("name", saved.getName());
        auditPayload.put("email", saved.getEmail());
        auditPayload.put("role", saved.getRole().name());

        auditService.record(
                principal.email(),
                "MANAGER_CREATED",
                "USER",
                String.valueOf(saved.getId()),
                auditPayload
        );

        return ManagerResponse.from(saved);
    }
}
