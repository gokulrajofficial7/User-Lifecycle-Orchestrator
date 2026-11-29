package com.ulo.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.audit.AuditLogRepository;
import com.ulo.audit.AuditService;
import com.ulo.common.config.BootstrapProperties;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AuthAndRbacTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private AuditService auditService;

    @Autowired
    private AccessControlService accessControlService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private User adminUser;
    private User managerUser;
    private User otherManagerUser;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM provisioning_tasks");
        jdbcTemplate.update("DELETE FROM access_grants");
        jdbcTemplate.update("DELETE FROM approval_requests");
        jdbcTemplate.update("DELETE FROM residue_findings");
        jdbcTemplate.update("DELETE FROM employees");
        userRepository.deleteAll();

        adminUser = new User();
        adminUser.setName("Alice Admin");
        adminUser.setEmail("admin@ulo.test");
        adminUser.setPasswordHash(passwordEncoder.encode("AdminPass123!"));
        adminUser.setRole(Role.HR_ADMIN);
        adminUser.setActive(true);
        adminUser = userRepository.save(adminUser);

        managerUser = new User();
        managerUser.setName("Bob Manager");
        managerUser.setEmail("manager@ulo.test");
        managerUser.setPasswordHash(passwordEncoder.encode("ManagerPass123!"));
        managerUser.setRole(Role.MANAGER);
        managerUser.setActive(true);
        managerUser = userRepository.save(managerUser);

        otherManagerUser = new User();
        otherManagerUser.setName("Carol Manager");
        otherManagerUser.setEmail("carol@ulo.test");
        otherManagerUser.setPasswordHash(passwordEncoder.encode("CarolPass123!"));
        otherManagerUser.setRole(Role.MANAGER);
        otherManagerUser.setActive(true);
        otherManagerUser = userRepository.save(otherManagerUser);
    }

    @Test
    void loginAndMeContractWorksForHrAdminAndManager() throws Exception {
        String loginBody = """
                {"email":"admin@ulo.test","password":"AdminPass123!"}
                """;

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").isNumber())
                .andExpect(jsonPath("$.user.id").value(adminUser.getId()))
                .andExpect(jsonPath("$.user.name").value("Alice Admin"))
                .andExpect(jsonPath("$.user.email").value("admin@ulo.test"))
                .andExpect(jsonPath("$.user.role").value("HR_ADMIN"))
                .andReturn();

        JsonNode json = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String token = json.get("accessToken").asText();

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(adminUser.getId()))
                .andExpect(jsonPath("$.name").value("Alice Admin"))
                .andExpect(jsonPath("$.email").value("admin@ulo.test"))
                .andExpect(jsonPath("$.role").value("HR_ADMIN"));

        assertThat(auditService.verifyChain().valid()).isTrue();
    }

    @Test
    void invalidCredentialsReturns401AndAuditsFailure() throws Exception {
        long beforeCount = auditLogRepository.count();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin@ulo.test","password":"WrongPassword!"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detail").value("Invalid credentials"));

        long afterCount = auditLogRepository.count();
        assertThat(afterCount).isGreaterThan(beforeCount);
        assertThat(auditService.verifyChain().valid()).isTrue();
    }

    @Test
    void validationErrorReturns400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"not-an-email","password":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void loginRateLimiterBlocksAfterMaxFailedAttempts() throws Exception {
        String badBody = """
                {"email":"ratelimit@ulo.test","password":"bad"}
                """;

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .header("X-Forwarded-For", "10.0.0.42")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(badBody))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Forwarded-For", "10.0.0.42")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badBody))
                .andExpect(status().isTooManyRequests())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
    }

    @Test
    void meRejectsInvalidJwtWith401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
    }

    @Test
    void rbacWithRealJwtEnforcesHrAdminOnAuditVerify() throws Exception {
        String adminToken = loginAndGetToken("admin@ulo.test", "AdminPass123!");
        String managerToken = loginAndGetToken("manager@ulo.test", "ManagerPass123!");

        mockMvc.perform(get("/api/v1/audit/verify")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));

        mockMvc.perform(get("/api/v1/audit/verify")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));
    }

    @Test
    void bootstrapRunnerIsIdempotentAndRequiresConfigInProd() {
        userRepository.deleteAll();

        BootstrapProperties props = new BootstrapProperties();
        props.setEmail("boot@ulo.test");
        props.setPassword("BootSecret123!");
        props.setName("Boot Admin");

        MockEnvironment prodEnv = new MockEnvironment().withProperty("spring.profiles.active", "prod");
        prodEnv.setActiveProfiles("prod");

        AdminBootstrapRunner runner = new AdminBootstrapRunner(
                userRepository, passwordEncoder, props, auditService, prodEnv
        );
        runner.run(new DefaultApplicationArguments());
        assertThat(userRepository.existsByEmailIgnoreCase("boot@ulo.test")).isTrue();

        long countAfterFirst = userRepository.count();
        runner.run(new DefaultApplicationArguments());
        assertThat(userRepository.count()).isEqualTo(countAfterFirst);

        // Missing credentials in prod when no HR_ADMIN exists must fail
        userRepository.deleteAll();
        BootstrapProperties emptyProps = new BootstrapProperties();
        AdminBootstrapRunner failingRunner = new AdminBootstrapRunner(
                userRepository, passwordEncoder, emptyProps, auditService, prodEnv
        );
        assertThatThrownBy(() -> failingRunner.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void managerOwnershipCheckRestrictsManagersToDirectReports() {
        jdbcTemplate.update(
                "INSERT INTO employees (employee_code, full_name, email, department, job_title, employment_type, manager_id, status, created_at, updated_at) " +
                        "VALUES ('EMP-001', 'Dev One', 'dev1@ulo.test', 'Engineering', 'SWE', 'FULL_TIME', ?, 'PROVISIONED', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                managerUser.getId()
        );
        Long employeeId = jdbcTemplate.queryForObject(
                "SELECT id FROM employees WHERE employee_code = 'EMP-001'", Long.class);

        var adminAuth = new UsernamePasswordAuthenticationToken(
                new UserPrincipal(adminUser.getId(), adminUser.getName(), adminUser.getEmail(), Role.HR_ADMIN),
                null);
        var managerAuth = new UsernamePasswordAuthenticationToken(
                new UserPrincipal(managerUser.getId(), managerUser.getName(), managerUser.getEmail(), Role.MANAGER),
                null);
        var otherManagerAuth = new UsernamePasswordAuthenticationToken(
                new UserPrincipal(otherManagerUser.getId(), otherManagerUser.getName(), otherManagerUser.getEmail(), Role.MANAGER),
                null);

        assertThat(accessControlService.isManagerOfEmployee(adminAuth, employeeId)).isTrue();
        assertThat(accessControlService.isManagerOfEmployee(managerAuth, employeeId)).isTrue();
        assertThat(accessControlService.isManagerOfEmployee(otherManagerAuth, employeeId)).isFalse();
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }
}
