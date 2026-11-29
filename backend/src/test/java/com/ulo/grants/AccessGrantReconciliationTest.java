package com.ulo.grants;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.audit.AuditService;
import com.ulo.auth.JwtService;
import com.ulo.connectors.ConnectorRouter;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.policies.Policy;
import com.ulo.policies.PolicyAction;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.policies.PolicyConditions;
import com.ulo.policies.PolicyRepository;
import com.ulo.policies.PolicyTrigger;
import com.ulo.provisioning.ConnectorOutcome;
import com.ulo.provisioning.ProvisioningService;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AccessGrantReconciliationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private PolicyRepository policyRepository;
    @Autowired private AccessGrantRepository grantRepository;
    @Autowired private ProvisioningService provisioningService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private AuditService auditService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private ConnectorRouter connectorRouter;

    private String adminToken;
    private Employee employee;

    @BeforeEach
    void setUp() throws Exception {
        jdbcTemplate.execute("DELETE FROM provisioning_tasks");
        jdbcTemplate.execute("DELETE FROM access_grants");
        jdbcTemplate.execute("DELETE FROM approval_requests");
        jdbcTemplate.execute("DELETE FROM residue_findings");
        employeeRepository.deleteAll();
        policyRepository.deleteAll();
        userRepository.deleteAll();

        User admin = new User();
        admin.setName("HR Admin");
        admin.setEmail("hr@ulo.local");
        admin.setPasswordHash(passwordEncoder.encode("StrongPass!123"));
        admin.setRole(Role.HR_ADMIN);
        admin.setActive(true);
        admin = userRepository.save(admin);
        adminToken = jwtService.generateToken(admin);

        employee = new Employee();
        employee.setName("Grant User");
        employee.setEmail("grant@ulo.local");
        employee.setGithubUsername("grant-gh");
        employee.setDepartment("Engineering");
        employee.setJobRole("Backend Engineer");
        employee.setEmploymentType(EmploymentType.FULL_TIME);
        employee.setLocation("Remote");
        employee.setStatus(EmployeeStatus.DRAFT);
        employee = employeeRepository.save(employee);

        Policy joiner = new Policy();
        joiner.setName("Joiner GH");
        joiner.setTrigger(PolicyTrigger.JOINER);
        joiner.setPriority(1);
        joiner.setEnabled(true);
        joiner.setRequiresApproval(true);
        joiner.setConditionsJson(objectMapper.writeValueAsString(new PolicyConditions(List.of(), List.of())));
        joiner.setActionsJson(objectMapper.writeValueAsString(List.of(
                new PolicyAction(PolicyApp.GITHUB, PolicyActionType.ADD_TO_TEAM, Map.of("teamSlug", "eng-core"))
        )));
        joiner.setTargetSystem("GITHUB");
        joiner.setEntitlementKey("ADD_TO_TEAM");
        policyRepository.save(joiner);

        Policy leaver = new Policy();
        leaver.setName("Leaver GH");
        leaver.setTrigger(PolicyTrigger.LEAVER);
        leaver.setPriority(1);
        leaver.setEnabled(true);
        leaver.setRequiresApproval(false);
        leaver.setConditionsJson(objectMapper.writeValueAsString(new PolicyConditions(List.of(), List.of())));
        leaver.setActionsJson(objectMapper.writeValueAsString(List.of(
                new PolicyAction(PolicyApp.GITHUB, PolicyActionType.REMOVE_FROM_TEAM, Map.of("teamSlug", "eng-core"))
        )));
        leaver.setTargetSystem("GITHUB");
        leaver.setEntitlementKey("REMOVE_FROM_TEAM");
        policyRepository.save(leaver);
    }

    @Test
    void approvalToProvisioningToGrantActivationAndLeaverRevocationWorksEndToEnd() throws Exception {
        when(connectorRouter.execute(any(), any())).thenReturn(ConnectorOutcome.ok("grant-gh"));

        // 1. Trigger JOINER -> PENDING_APPROVAL
        MvcResult trig = mockMvc.perform(post("/api/v1/employees/" + employee.getId() + "/trigger")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"trigger\":\"JOINER\"}"))
                .andExpect(status().isOk())
                .andReturn();
        Long approvalId = objectMapper.readTree(trig.getResponse().getContentAsString())
                .get("approvalRequestId").asLong();

        // 2. Approve -> tasks dispatched -> runDueTasks activates grant
        mockMvc.perform(post("/api/v1/approvals/" + approvalId + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        provisioningService.runDueTasks(10, "hr@ulo.local");

        mockMvc.perform(get("/api/v1/grants")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("employeeId", String.valueOf(employee.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].entitlementKey").value("eng-core"));

        assertThat(employeeRepository.findById(employee.getId()).orElseThrow().getStatus())
                .isEqualTo(EmployeeStatus.PROVISIONED);

        // 3. Trigger LEAVER (no approval) -> runDueTasks revokes grant & marks employee REVOKED
        mockMvc.perform(post("/api/v1/employees/" + employee.getId() + "/trigger")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"trigger\":\"LEAVER\"}"))
                .andExpect(status().isOk());

        provisioningService.runDueTasks(10, "hr@ulo.local");

        AccessGrant grant = grantRepository.findAll().get(0);
        assertThat(grant.getStatus()).isEqualTo(AccessGrantStatus.REVOKED);
        assertThat(grant.getRevokedAt()).isNotNull();
        assertThat(employeeRepository.findById(employee.getId()).orElseThrow().getStatus())
                .isEqualTo(EmployeeStatus.REVOKED);
        assertThat(auditService.verifyChain().valid()).isTrue();
    }
}
