package com.ulo.policies;

import com.ulo.audit.AuditLogRepository;
import com.ulo.audit.AuditService;
import com.ulo.auth.JwtService;
import com.ulo.grants.AccessGrantRefRepository;
import com.ulo.provisioning.ProvisioningTaskRefRepository;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class PolicyControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private PolicyRepository policyRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private AuditService auditService;
    @Autowired private ProvisioningTaskRefRepository provisioningTaskRefRepository;
    @Autowired private AccessGrantRefRepository accessGrantRefRepository;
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
        policyRepository.deleteAll();
        userRepository.deleteAll();

        User admin = new User();
        admin.setName("HR Admin");
        admin.setEmail("hr@ulo.local");
        admin.setPasswordHash(passwordEncoder.encode("AdminPass!1234"));
        admin.setRole(Role.HR_ADMIN);
        admin.setActive(true);
        admin = userRepository.save(admin);

        User mgr = new User();
        mgr.setName("Manager");
        mgr.setEmail("mgr@ulo.local");
        mgr.setPasswordHash(passwordEncoder.encode("MgrPass!12345"));
        mgr.setRole(Role.MANAGER);
        mgr.setActive(true);
        mgr = userRepository.save(mgr);

        adminToken = jwtService.generateToken(admin);
        managerToken = jwtService.generateToken(mgr);
    }

    @Test
    void hrAdminCanCreateUpdateToggleSimulateAndAuditWithoutSideEffects() throws Exception {
        String createJson = """
                {
                  "name": "Eng Joiner Policy",
                  "trigger": "JOINER",
                  "conditions": {
                    "all": [{"field": "department", "op": "EQ", "value": "Engineering"}],
                    "any": []
                  },
                  "actions": [
                    {"app": "GITHUB", "type": "ADD_TO_TEAM", "params": {"teamSlug": "eng-core"}}
                  ],
                  "requiresApproval": true,
                  "approver": "MANAGER",
                  "defaultExpiryDays": 90,
                  "priority": 1,
                  "enabled": true
                }
                """;

        MvcResult createResult = mockMvc.perform(post("/api/v1/policies")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Eng Joiner Policy"))
                .andExpect(jsonPath("$.version").value(0))
                .andReturn();

        Long policyId = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(createResult.getResponse().getContentAsString())
                .get("id").asLong();

        // Simulate dry-run
        String simJson = """
                {
                  "trigger": "JOINER",
                  "employee": {
                    "department": "Engineering",
                    "role": "Backend Engineer",
                    "employmentType": "FULL_TIME",
                    "location": "Remote"
                  }
                }
                """;
        mockMvc.perform(post("/api/v1/policies/simulate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(simJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchedPolicies.length()").value(1))
                .andExpect(jsonPath("$.actions.length()").value(1))
                .andExpect(jsonPath("$.requiresApproval").value(true))
                .andExpect(jsonPath("$.defaultExpiryDays").value(90));

        assertThat(provisioningTaskRefRepository.count()).isZero();
        assertThat(accessGrantRefRepository.count()).isZero();

        // Update with valid version 0 -> increments to 1
        String updateJson = """
                {
                  "name": "Eng Joiner Policy",
                  "trigger": "JOINER",
                  "conditions": {
                    "all": [{"field": "department", "op": "EQ", "value": "Engineering"}],
                    "any": []
                  },
                  "actions": [
                    {"app": "GITHUB", "type": "ADD_TO_TEAM", "params": {"teamSlug": "eng-core"}}
                  ],
                  "requiresApproval": false,
                  "approver": "MANAGER",
                  "defaultExpiryDays": 60,
                  "priority": 1,
                  "enabled": true,
                  "version": 0
                }
                """;
        mockMvc.perform(put("/api/v1/policies/" + policyId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.defaultExpiryDays").value(60));

        // Stale version 0 -> 409 Conflict
        mockMvc.perform(put("/api/v1/policies/" + policyId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateJson))
                .andExpect(status().isConflict());

        // Toggle off -> disabled policy excluded from simulation
        mockMvc.perform(post("/api/v1/policies/" + policyId + "/toggle")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        mockMvc.perform(post("/api/v1/policies/simulate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(simJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matchedPolicies.length()").value(0))
                .andExpect(jsonPath("$.unmatchedPolicies[0].reason").value("Policy is disabled"));

        assertThat(auditLogRepository.findAll().stream()
                .map(a -> a.getAction()))
                .contains("POLICY_CREATED", "POLICY_UPDATED", "POLICY_TOGGLED");
        assertThat(auditService.verifyChain().valid()).isTrue();
    }

    @Test
    void managerCanReadPoliciesButCannotMutate() throws Exception {
        mockMvc.perform(get("/api/v1/policies")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk());

        String createJson = """
                {
                  "name": "Unauthorized Policy",
                  "trigger": "JOINER",
                  "conditions": {"all": [], "any": []},
                  "actions": [{"app": "SLACK", "type": "NOTIFY", "params": {"channel": "#all"}}],
                  "priority": 1
                }
                """;
        mockMvc.perform(post("/api/v1/policies")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidPolicyJsonAndUnknownFieldsReturn400() throws Exception {
        String unknownFieldJson = """
                {
                  "name": "Invalid Policy",
                  "trigger": "JOINER",
                  "unknownField": "should-fail",
                  "actions": [{"app": "GITHUB", "type": "ADD_TO_TEAM", "params": {}}],
                  "priority": 1
                }
                """;

        mockMvc.perform(post("/api/v1/policies")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(unknownFieldJson))
                .andExpect(status().isBadRequest());
    }
}
