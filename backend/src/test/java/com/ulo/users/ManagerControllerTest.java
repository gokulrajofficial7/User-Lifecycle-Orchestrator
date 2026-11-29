package com.ulo.users;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.audit.AuditLogRepository;
import com.ulo.audit.AuditService;
import com.ulo.auth.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ManagerControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private AuditService auditService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private String adminToken;
    private String managerToken;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM provisioning_tasks");
        jdbcTemplate.execute("DELETE FROM access_grants");
        jdbcTemplate.execute("DELETE FROM approval_requests");
        jdbcTemplate.execute("DELETE FROM residue_findings");
        jdbcTemplate.execute("DELETE FROM employees");
        userRepository.deleteAll();

        User admin = new User();
        admin.setName("HR Admin");
        admin.setEmail("hr@ulo.local");
        admin.setPasswordHash(passwordEncoder.encode("AdminPass!1234"));
        admin.setRole(Role.HR_ADMIN);
        admin.setActive(true);
        admin = userRepository.save(admin);

        User mgr = new User();
        mgr.setName("Existing Manager");
        mgr.setEmail("existing.mgr@ulo.local");
        mgr.setPasswordHash(passwordEncoder.encode("MgrPass!12345"));
        mgr.setRole(Role.MANAGER);
        mgr.setActive(true);
        mgr = userRepository.save(mgr);

        adminToken = jwtService.generateToken(admin);
        managerToken = jwtService.generateToken(mgr);
    }

    @Test
    void hrAdminCanCreateAndListManagerWithBcryptAndAudit() throws Exception {
        ManagerCreateRequest req = new ManagerCreateRequest(
                "New Manager",
                "new.manager@ulo.local",
                "SecureMgr#2026"
        );

        MvcResult result = mockMvc.perform(post("/api/v1/users/managers")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("New Manager"))
                .andExpect(jsonPath("$.email").value("new.manager@ulo.local"))
                .andExpect(jsonPath("$.role").value("MANAGER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        assertThat(responseBody).doesNotContain("SecureMgr#2026");

        User saved = userRepository.findByEmailIgnoreCase("new.manager@ulo.local").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.MANAGER);
        assertThat(saved.getPasswordHash()).isNotEqualTo("SecureMgr#2026");
        assertThat(passwordEncoder.matches("SecureMgr#2026", saved.getPasswordHash())).isTrue();

        mockMvc.perform(get("/api/v1/users/managers")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        assertThat(auditLogRepository.findAll().stream()
                .anyMatch(a -> "MANAGER_CREATED".equals(a.getAction()))).isTrue();
        assertThat(auditService.verifyChain().valid()).isTrue();
    }

    @Test
    void managerCannotCreateOrListManagers() throws Exception {
        ManagerCreateRequest req = new ManagerCreateRequest(
                "Unauthorized Manager",
                "unauth.mgr@ulo.local",
                "SecureMgr#2026"
        );

        mockMvc.perform(post("/api/v1/users/managers")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/users/managers")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void duplicateEmailAndWeakPasswordAreRejected() throws Exception {
        ManagerCreateRequest dup = new ManagerCreateRequest(
                "Dup Manager",
                "existing.mgr@ulo.local",
                "SecureMgr#2026"
        );
        mockMvc.perform(post("/api/v1/users/managers")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dup)))
                .andExpect(status().isConflict());

        ManagerCreateRequest weak = new ManagerCreateRequest(
                "Weak Manager",
                "weak.mgr@ulo.local",
                "weak"
        );
        mockMvc.perform(post("/api/v1/users/managers")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(weak)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.initialPassword").exists());
    }
}
