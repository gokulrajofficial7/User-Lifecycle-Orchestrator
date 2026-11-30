package com.ulo.security;

import com.ulo.common.config.JwtProperties;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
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

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class SecurityHardeningTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtProperties jwtProperties;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private User admin;
    private User managerA;
    private User managerB;
    private Employee employeeOfManagerA;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM access_grants");
        jdbcTemplate.execute("DELETE FROM provisioning_tasks");
        jdbcTemplate.execute("DELETE FROM approval_requests");
        jdbcTemplate.execute("DELETE FROM employees");
        jdbcTemplate.execute("DELETE FROM policies");
        jdbcTemplate.execute("DELETE FROM integration_configs");
        jdbcTemplate.execute("DELETE FROM users");

        admin = saveUser("Sec Admin", "sec-admin@ulo.test", Role.HR_ADMIN);
        managerA = saveUser("Manager A", "sec-mgr-a@ulo.test", Role.MANAGER);
        managerB = saveUser("Manager B", "sec-mgr-b@ulo.test", Role.MANAGER);

        Employee emp = new Employee();
        emp.setName("Alice Target");
        emp.setEmail("alice.target@ulo.test");
        emp.setDepartment("Engineering");
        emp.setJobRole("Backend Engineer");
        emp.setEmploymentType(EmploymentType.FULL_TIME);
        emp.setStatus(EmployeeStatus.DRAFT);
        emp.setManager(managerA);
        employeeOfManagerA = employeeRepository.save(emp);
    }

    private User saveUser(String name, String email, Role role) {
        User u = new User();
        u.setName(name);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("StrongPass!123"));
        u.setRole(role);
        return userRepository.save(u);
    }

    private String loginAs(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPass!123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        return com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(body).get("accessToken").asText();
    }

    private SecretKey signingKey() {
        return Keys.hmacShaKeyFor(jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void rejectsTamperedExpiredWrongIssuerAndWrongAudienceJwts() throws Exception {
        String validToken = loginAs(admin.getEmail());
        String tamperedToken = validToken.substring(0, validToken.length() - 4) + "AAAA";

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + tamperedToken))
                .andExpect(status().isUnauthorized());

        String expiredToken = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(admin.getEmail())
                .issuer(jwtProperties.getIssuer())
                .audience().add(jwtProperties.getAudience()).and()
                .issuedAt(Date.from(Instant.now().minusSeconds(7200)))
                .expiration(Date.from(Instant.now().minusSeconds(60)))
                .claim("uid", admin.getId())
                .claim("name", admin.getName())
                .claim("role", admin.getRole().name())
                .signWith(signingKey())
                .compact();

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());

        String wrongIssuerToken = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(admin.getEmail())
                .issuer("evil-issuer")
                .audience().add(jwtProperties.getAudience()).and()
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(600)))
                .claim("uid", admin.getId())
                .claim("name", admin.getName())
                .claim("role", admin.getRole().name())
                .signWith(signingKey())
                .compact();

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + wrongIssuerToken))
                .andExpect(status().isUnauthorized());

        String wrongAudienceToken = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(admin.getEmail())
                .issuer(jwtProperties.getIssuer())
                .audience().add("other-service").and()
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plusSeconds(600)))
                .claim("uid", admin.getId())
                .claim("name", admin.getName())
                .claim("role", admin.getRole().name())
                .signWith(signingKey())
                .compact();

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + wrongAudienceToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesJwtAgainstProtectedEndpoints() throws Exception {
        String token = loginAs(admin.getEmail());

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void managerCannotAccessAnotherManagersEmployeeOrAdminEndpoints() throws Exception {
        String managerBToken = loginAs(managerB.getEmail());

        mockMvc.perform(get("/api/v1/employees/" + employeeOfManagerA.getId())
                        .header("Authorization", "Bearer " + managerBToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/employees/" + employeeOfManagerA.getId() + "/trigger")
                        .header("Authorization", "Bearer " + managerBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"trigger\":\"JOINER\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/integrations")
                        .header("Authorization", "Bearer " + managerBToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/users/managers")
                        .header("Authorization", "Bearer " + managerBToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void blocksSsrfTargetsInIntegrationConfigBaseUrl() throws Exception {
        String adminToken = loginAs(admin.getEmail());

        mockMvc.perform(put("/api/v1/integrations/GITHUB")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"baseUrl\":\"http://169.254.169.254/latest/meta-data\",\"nonSecretSettings\":{}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("loopback or internal hosts")));

        mockMvc.perform(put("/api/v1/integrations/SLACK")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"baseUrl\":\"http://127.0.0.1:8080/internal\",\"nonSecretSettings\":{}}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void setsSecurityHeadersRejectsDisallowedCorsAndHandlesSqlInjectionAndMalformedJsonSafely() throws Exception {
        String adminToken = loginAs(admin.getEmail());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'none'")));

        mockMvc.perform(options("/api/v1/employees")
                        .header("Origin", "https://evil.example.com")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/employees")
                        .param("search", "' OR '1'='1'; DROP TABLE employees;--")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{malformed-json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rateLimitsExcessiveLifecycleTriggerRequests() throws Exception {
        String managerAToken = loginAs(managerA.getEmail());

        for (int i = 0; i < 20; i++) {
            mockMvc.perform(post("/api/v1/employees/" + employeeOfManagerA.getId() + "/trigger")
                            .header("Authorization", "Bearer " + managerAToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"trigger\":\"MOVER\"}"))
                    .andExpect(status().isBadRequest());
        }

        mockMvc.perform(post("/api/v1/employees/" + employeeOfManagerA.getId() + "/trigger")
                        .header("Authorization", "Bearer " + managerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"trigger\":\"MOVER\"}"))
                .andExpect(status().isTooManyRequests());
    }
}
