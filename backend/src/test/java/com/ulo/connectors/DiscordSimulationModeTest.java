package com.ulo.connectors;

import com.ulo.approvals.ApprovalDecisionRequest;
import com.ulo.approvals.ApprovalService;
import com.ulo.approvals.ApprovalStatus;
import com.ulo.approvals.LifecycleTriggerResponse;
import com.ulo.audit.AuditLog;
import com.ulo.audit.AuditLogRepository;
import com.ulo.auth.UserPrincipal;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantResponse;
import com.ulo.grants.AccessGrantService;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.policies.Policy;
import com.ulo.policies.PolicyApp;
import com.ulo.policies.PolicyRepository;
import com.ulo.policies.PolicyTrigger;
import com.ulo.provisioning.ProvisioningService;
import com.ulo.provisioning.ProvisioningTask;
import com.ulo.provisioning.ProvisioningTaskRepository;
import com.ulo.provisioning.ProvisioningTaskStatus;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "ulo.connectors.simulated-mode=true",
        "ulo.connectors.discord-bot-token=",
        "ulo.connectors.discord-guild-id="
})
class DiscordSimulationModeTest {

    @Autowired private ApprovalService approvalService;
    @Autowired private ProvisioningService provisioningService;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PolicyRepository policyRepository;
    @Autowired private ProvisioningTaskRepository taskRepository;
    @Autowired private AccessGrantRepository grantRepository;
    @Autowired private AccessGrantService accessGrantService;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private ConnectorProperties connectorProperties;

    private User managerUser;
    private UserPrincipal managerPrincipal;

    @BeforeEach
    void setUp() {
        taskRepository.deleteAll();
        grantRepository.deleteAll();
        policyRepository.deleteAll();

        managerUser = new User();
        managerUser.setEmail("sim.mgr." + System.nanoTime() + "@technova.dev");
        managerUser.setName("Sim Manager");
        managerUser.setRole(Role.MANAGER);
        managerUser.setPasswordHash("hashed");
        managerUser.setActive(true);
        managerUser = userRepository.save(managerUser);
        managerPrincipal = new UserPrincipal(managerUser.getId(), managerUser.getEmail(), managerUser.getName(), Role.MANAGER);
    }

    @Test
    void approvalRequiredThenSimulatedDiscordProvisioningMarksSimulatedAndSimulatedAssignedWithAudit() {
        Policy discordPolicy = new Policy();
        discordPolicy.setName("Discord Engineering Sim");
        discordPolicy.setTrigger(PolicyTrigger.JOINER);
        discordPolicy.setTargetSystem("DISCORD");
        discordPolicy.setEntitlementKey("dev-role");
        discordPolicy.setEnabled(true);
        discordPolicy.setRequiresApproval(true);
        discordPolicy.setConditionsJson("{\"all\":[{\"field\":\"department\",\"op\":\"EQ\",\"value\":\"Engineering\"}],\"any\":[]}");
        discordPolicy.setActionsJson("[{\"app\":\"DISCORD\",\"type\":\"ASSIGN_ROLE\",\"params\":{\"role\":\"dev-role\"}}]");
        policyRepository.save(discordPolicy);

        Employee emp = new Employee();
        emp.setEmployeeCode("TN-SIM-1");
        emp.setName("Sim Joiner");
        emp.setEmail("sim.joiner." + System.nanoTime() + "@technova.dev");
        emp.setDepartment("Engineering");
        emp.setJobRole("Developer");
        emp.setEmploymentType(EmploymentType.FULL_TIME);
        emp.setManager(managerUser);
        emp.setStatus(EmployeeStatus.DRAFT);
        emp = employeeRepository.save(emp);

        // 1. Trigger Joiner -> requires manager approval; no task created yet
        LifecycleTriggerResponse triggered = approvalService.triggerLifecycle(emp.getId(), PolicyTrigger.JOINER, managerPrincipal);
        assertThat(triggered.requiresApproval()).isTrue();
        assertThat(triggered.approvalRequestId()).isNotNull();
        assertThat(taskRepository.findAllByEmployeeIdOrderByCreatedAtDesc(emp.getId())).isEmpty();

        // 2. Authorized manager approves -> task queued
        var approved = approvalService.approve(triggered.approvalRequestId(), new ApprovalDecisionRequest("Approved for dev"), managerPrincipal);
        assertThat(approved.status()).isEqualTo(ApprovalStatus.APPROVED);

        List<ProvisioningTask> queued = taskRepository.findAllByEmployeeIdOrderByCreatedAtDesc(emp.getId());
        assertThat(queued).hasSize(1);
        assertThat(queued.get(0).getTargetSystem()).isEqualTo(PolicyApp.DISCORD);

        // 3. Worker executes in SIMULATED mode without calling live Discord API
        int processed = provisioningService.runDueTasks(10, "outbox-worker");
        assertThat(processed).isEqualTo(1);

        ProvisioningTask doneTask = taskRepository.findById(queued.get(0).getId()).orElseThrow();
        assertThat(doneTask.getStatus()).isEqualTo(ProvisioningTaskStatus.DONE);
        assertThat(doneTask.getExecutionMode()).isEqualTo("SIMULATED");

        AccessGrant grant = grantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(emp.getId()).get(0);
        assertThat(grant.getStatus()).isEqualTo(AccessGrantStatus.ACTIVE);
        assertThat(grant.getExecutionMode()).isEqualTo("SIMULATED");
        assertThat(grant.getExternalAccountId()).startsWith("DEMO-SIMULATED:discord-");

        AccessGrantResponse dto = accessGrantService.listGrants(emp.getId(), null, managerPrincipal).get(0);
        assertThat(dto.executionMode()).isEqualTo("SIMULATED");
        assertThat(dto.simulatedRoleStatus()).isEqualTo("SIMULATED_ASSIGNED");

        // 4. Audit records identify simulated execution
        List<AuditLog> audits = auditLogRepository.findAll();
        assertThat(audits).anySatisfy(a -> {
            assertThat(a.getAction()).isEqualTo("PROVISIONING_TASK_DONE");
            assertThat(a.getPayloadJson()).contains("\"executionMode\":\"SIMULATED\"");
        });
        assertThat(audits).anySatisfy(a -> {
            assertThat(a.getAction()).isEqualTo("GRANT_ACTIVATED");
            assertThat(a.getPayloadJson()).contains("\"simulated\":true");
        });
    }

    @Test
    void configuredDiscordFailureIsNotConvertedToSimulatedSuccess() {
        connectorProperties.setDiscordBotToken("fake-token");
        connectorProperties.setDiscordGuildId("fake-guild");
        connectorProperties.setDiscordApiBase("http://127.0.0.1:1");
        try {
            Employee emp = new Employee();
            emp.setEmployeeCode("TN-FAIL-1");
            emp.setName("Live Fail");
            emp.setEmail("live.fail." + System.nanoTime() + "@technova.dev");
            emp.setDepartment("Engineering");
            emp.setJobRole("Developer");
            emp.setEmploymentType(EmploymentType.FULL_TIME);
            emp.setDiscordId("1234567890");
            emp.setStatus(EmployeeStatus.PROVISIONING);
            emp.setPlanVersion(1L);
            emp = employeeRepository.save(emp);

            ProvisioningTask task = new ProvisioningTask();
            task.setEmployee(emp);
            task.setTargetSystem(PolicyApp.DISCORD);
            task.setOperation(com.ulo.policies.PolicyActionType.ASSIGN_ROLE);
            task.setEntitlementKey("dev-role");
            task.setStatus(ProvisioningTaskStatus.PENDING);
            task.setPlanVersion(1L);
            task.setMaxAttempts(1);
            task.setIdempotencyKey("emp:" + emp.getId() + ":v1:DISCORD:ASSIGN_ROLE:dev-role");
            task = taskRepository.save(task);

            provisioningService.runDueTasks(10, "outbox-worker");

            ProvisioningTask failed = taskRepository.findById(task.getId()).orElseThrow();
            assertThat(failed.getStatus()).isEqualTo(ProvisioningTaskStatus.DEAD);
            assertThat(failed.getExecutionMode()).isNull();
            assertThat(grantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(emp.getId())).isEmpty();
        } finally {
            connectorProperties.setDiscordBotToken("");
            connectorProperties.setDiscordGuildId("");
            connectorProperties.setDiscordApiBase("https://discord.com/api/v10");
        }
    }
}
