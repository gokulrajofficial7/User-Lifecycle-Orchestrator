package com.ulo.provisioning;

import com.ulo.audit.AuditLogRepository;
import com.ulo.audit.AuditService;
import com.ulo.auth.JwtService;
import com.ulo.connectors.ConnectorRouter;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.policies.PolicySimulationResponse;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ProvisioningServiceTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ProvisioningService provisioningService;
    @Autowired private ProvisioningTaskRepository taskRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private AuditService auditService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private ConnectorRouter connectorExecutor;

    private String adminToken;
    private Employee employee;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM provisioning_tasks");
        jdbcTemplate.execute("DELETE FROM access_grants");
        jdbcTemplate.execute("DELETE FROM approval_requests");
        jdbcTemplate.execute("DELETE FROM residue_findings");
        employeeRepository.deleteAll();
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
        employee.setName("Prov User");
        employee.setEmail("prov@ulo.local");
        employee.setDepartment("Engineering");
        employee.setJobRole("Backend Engineer");
        employee.setEmploymentType(EmploymentType.FULL_TIME);
        employee.setLocation("Remote");
        employee.setStatus(EmployeeStatus.PROVISIONING);
        employee.setPlanVersion(1L);
        employee = employeeRepository.save(employee);
    }

    private PolicySimulationResponse singleActionPlan() {
        return new PolicySimulationResponse(
                List.of(new PolicySimulationResponse.MatchedPolicy(1L, "Eng", 1)),
                List.of(),
                List.of(new PolicySimulationResponse.SimulatedAction(
                        PolicyApp.GITHUB, PolicyActionType.ADD_TO_TEAM, Map.of("teamSlug", "eng"), List.of(1L)
                )),
                false,
                90,
                List.of()
        );
    }

    @Test
    void executesSuccessfullyReconcilesEmployeeAndDeduplicatesByIdempotencyKey() {
        when(connectorExecutor.execute(any(), any())).thenReturn(ConnectorOutcome.ok("gh-user-1"));

        int first = provisioningService.dispatchPlan(employee, singleActionPlan(), null, "hr@ulo.local");
        int duplicate = provisioningService.dispatchPlan(employee, singleActionPlan(), null, "hr@ulo.local");

        assertThat(first).isEqualTo(1);
        assertThat(duplicate).isZero();

        int processed = provisioningService.runDueTasks(10, "hr@ulo.local");
        assertThat(processed).isEqualTo(1);

        ProvisioningTask task = taskRepository.findAll().get(0);
        assertThat(task.getStatus()).isEqualTo(ProvisioningTaskStatus.DONE);
        assertThat(task.getExecutedAt()).isNotNull();
        assertThat(employeeRepository.findById(employee.getId()).orElseThrow().getStatus())
                .isEqualTo(EmployeeStatus.PROVISIONED);
        assertThat(auditService.verifyChain().valid()).isTrue();
    }

    @Test
    void transientFailureSchedulesBackoffAndPermanentFailureMovesToDeadAndPartialFailure() throws Exception {
        when(connectorExecutor.execute(any(), any()))
                .thenReturn(ConnectorOutcome.transientError("RATE_LIMIT", "429 from GitHub"))
                .thenReturn(ConnectorOutcome.permanentError("FORBIDDEN", "Missing org permission"));

        provisioningService.dispatchPlan(employee, singleActionPlan(), null, "hr@ulo.local");
        provisioningService.runDueTasks(10, "hr@ulo.local");

        ProvisioningTask afterTransient = taskRepository.findAll().get(0);
        assertThat(afterTransient.getStatus()).isEqualTo(ProvisioningTaskStatus.FAILED_RETRYING);
        assertThat(afterTransient.getAttemptCount()).isEqualTo(1);
        assertThat(afterTransient.getNextRetryAt()).isNotNull();

        // Force retry now via API -> transitions to PENDING -> runDueTasks hits permanent error -> DEAD
        mockMvc.perform(post("/api/v1/provisioning/tasks/" + afterTransient.getId() + "/retry")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));

        provisioningService.runDueTasks(10, "hr@ulo.local");
        ProvisioningTask afterPermanent = taskRepository.findById(afterTransient.getId()).orElseThrow();
        assertThat(afterPermanent.getStatus()).isEqualTo(ProvisioningTaskStatus.DEAD);
        assertThat(employeeRepository.findById(employee.getId()).orElseThrow().getStatus())
                .isEqualTo(EmployeeStatus.PARTIAL_FAILURE);
    }

    @Test
    void stalePlanVersionTasksAreCancelledInsteadOfExecuted() {
        provisioningService.dispatchPlan(employee, singleActionPlan(), null, "hr@ulo.local");

        // Advance employee planVersion (e.g. LEAVER superseded JOINER)
        employee.setPlanVersion(2L);
        employeeRepository.save(employee);

        provisioningService.runDueTasks(10, "hr@ulo.local");
        ProvisioningTask task = taskRepository.findAll().get(0);
        assertThat(task.getStatus()).isEqualTo(ProvisioningTaskStatus.CANCELLED);
        assertThat(task.getErrorCode()).isEqualTo("STALE_PLAN");
        assertThat(auditLogRepository.findAll().stream().map(a -> a.getAction()))
                .contains("PROVISIONING_TASK_CANCELLED");
    }
}
