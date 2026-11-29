package com.ulo.approvals;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.audit.AuditLogRepository;
import com.ulo.audit.AuditService;
import com.ulo.auth.JwtService;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.policies.Policy;
import com.ulo.policies.PolicyAction;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.policies.PolicyCondition;
import com.ulo.policies.PolicyConditions;
import com.ulo.policies.PolicyField;
import com.ulo.policies.PolicyOperator;
import com.ulo.policies.PolicyRepository;
import com.ulo.policies.PolicyTrigger;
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

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ApprovalServiceTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private PolicyRepository policyRepository;
    @Autowired private ApprovalRequestRepository approvalRequestRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private AuditService auditService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private User admin;
    private User managerA;
    private User managerB;
    private String adminToken;
    private String managerAToken;
    private String managerBToken;

    @BeforeEach
    void setUp() throws Exception {
        jdbcTemplate.execute("DELETE FROM provisioning_tasks");
        jdbcTemplate.execute("DELETE FROM access_grants");
        jdbcTemplate.execute("DELETE FROM approval_requests");
        jdbcTemplate.execute("DELETE FROM residue_findings");
        employeeRepository.deleteAll();
        policyRepository.deleteAll();
        userRepository.deleteAll();

        admin = createUser("Admin", "hr@ulo.local", Role.HR_ADMIN);
        managerA = createUser("Manager A", "mgra@ulo.local", Role.MANAGER);
        managerB = createUser("Manager B", "mgrb@ulo.local", Role.MANAGER);

        adminToken = jwtService.generateToken(admin);
        managerAToken = jwtService.generateToken(managerA);
        managerBToken = jwtService.generateToken(managerB);

        Policy p = new Policy();
        p.setName("Eng Joiner Approval");
        p.setTrigger(PolicyTrigger.JOINER);
        p.setPriority(1);
        p.setEnabled(true);
        p.setRequiresApproval(true);
        p.setApprover("MANAGER");
        p.setConditionsJson(objectMapper.writeValueAsString(new PolicyConditions(
                List.of(new PolicyCondition(PolicyField.DEPARTMENT, PolicyOperator.EQ, objectMapper.readTree("\"Engineering\""))),
                List.of()
        )));
        p.setActionsJson(objectMapper.writeValueAsString(List.of(
                new PolicyAction(PolicyApp.GITHUB, PolicyActionType.ADD_TO_TEAM, Map.of("teamSlug", "eng"))
        )));
        p.setTargetSystem("GITHUB");
        p.setEntitlementKey("ADD_TO_TEAM");
        policyRepository.save(p);
    }

    private User createUser(String name, String email, Role role) {
        User u = new User();
        u.setName(name);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("StrongPass!123"));
        u.setRole(role);
        u.setActive(true);
        return userRepository.save(u);
    }

    private Employee createEmployee(String email, User manager, EmployeeStatus status) {
        Employee e = new Employee();
        e.setName("Test Employee");
        e.setEmail(email);
        e.setDepartment("Engineering");
        e.setJobRole("Backend Engineer");
        e.setEmploymentType(EmploymentType.FULL_TIME);
        e.setLocation("Remote");
        e.setManager(manager);
        e.setStatus(status);
        return employeeRepository.save(e);
    }

    @Test
    void authorizedManagerApprovalWorksAndPreventsDuplicateOrCrossManagerAccess() throws Exception {
        Employee emp = createEmployee("emp1@ulo.local", managerA, EmployeeStatus.DRAFT);

        MvcResult triggerRes = mockMvc.perform(post("/api/v1/employees/" + emp.getId() + "/trigger")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"trigger\":\"JOINER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.requiresApproval").value(true))
                .andReturn();

        Long approvalId = objectMapper.readTree(triggerRes.getResponse().getContentAsString())
                .get("approvalRequestId").asLong();

        // Manager B cannot view or approve Manager A's employee
        mockMvc.perform(get("/api/v1/approvals/" + approvalId)
                        .header("Authorization", "Bearer " + managerBToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/approvals/" + approvalId + "/approve")
                        .header("Authorization", "Bearer " + managerBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Not mine\"}"))
                .andExpect(status().isForbidden());

        // Manager A approves -> 200
        mockMvc.perform(post("/api/v1/approvals/" + approvalId + "/approve")
                        .header("Authorization", "Bearer " + managerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Approved by manager\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.tokenHash").doesNotExist());

        // Duplicate decision -> 409 Conflict
        mockMvc.perform(post("/api/v1/approvals/" + approvalId + "/approve")
                        .header("Authorization", "Bearer " + managerAToken))
                .andExpect(status().isConflict());

        assertThat(employeeRepository.findById(emp.getId()).orElseThrow().getStatus())
                .isEqualTo(EmployeeStatus.PROVISIONING);
        assertThat(auditLogRepository.findAll().stream().map(a -> a.getAction()))
                .contains("APPROVAL_REQUESTED", "APPROVAL_APPROVED");
        assertThat(auditService.verifyChain().valid()).isTrue();
    }

    @Test
    void rejectionExpiryCancellationAndInvalidTransitionsHandledSafely() throws Exception {
        Employee emp = createEmployee("emp2@ulo.local", managerA, EmployeeStatus.DRAFT);

        // Invalid MOVER trigger from DRAFT -> 400
        mockMvc.perform(post("/api/v1/employees/" + emp.getId() + "/trigger")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"trigger\":\"MOVER\"}"))
                .andExpect(status().isBadRequest());

        // Trigger JOINER -> PENDING_APPROVAL
        MvcResult triggerRes = mockMvc.perform(post("/api/v1/employees/" + emp.getId() + "/trigger")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"trigger\":\"JOINER\"}"))
                .andExpect(status().isOk())
                .andReturn();

        Long approvalId = objectMapper.readTree(triggerRes.getResponse().getContentAsString())
                .get("approvalRequestId").asLong();

        // Reject -> returns employee to DRAFT
        mockMvc.perform(post("/api/v1/approvals/" + approvalId + "/reject")
                        .header("Authorization", "Bearer " + managerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Role needs update\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        assertThat(employeeRepository.findById(emp.getId()).orElseThrow().getStatus())
                .isEqualTo(EmployeeStatus.DRAFT);

        // Re-trigger and expire request
        MvcResult trigger2 = mockMvc.perform(post("/api/v1/employees/" + emp.getId() + "/trigger")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"trigger\":\"JOINER\"}"))
                .andExpect(status().isOk())
                .andReturn();
        Long expiredId = objectMapper.readTree(trigger2.getResponse().getContentAsString())
                .get("approvalRequestId").asLong();

        ApprovalRequest ar = approvalRequestRepository.findById(expiredId).orElseThrow();
        ar.setExpiresAt(Instant.now().minus(1, ChronoUnit.HOURS));
        approvalRequestRepository.save(ar);

        mockMvc.perform(post("/api/v1/approvals/" + expiredId + "/approve")
                        .header("Authorization", "Bearer " + managerAToken))
                .andExpect(status().isConflict());
        assertThat(approvalRequestRepository.findById(expiredId).orElseThrow().getStatus())
                .isEqualTo(ApprovalStatus.EXPIRED);
    }
}
