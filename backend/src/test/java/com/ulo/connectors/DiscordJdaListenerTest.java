package com.ulo.connectors;

import com.ulo.audit.AuditLogRepository;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.provisioning.ConnectorOutcome;
import com.ulo.provisioning.ProvisioningTask;
import com.ulo.provisioning.ProvisioningTaskRepository;
import com.ulo.provisioning.ProvisioningTaskStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "ulo.connectors.discord-guild-id=guild-123",
        "ulo.connectors.discord-jda-enabled=false"
})
class DiscordJdaListenerTest {

    @Autowired private DiscordGuildMemberJoinService joinService;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private AccessGrantRepository accessGrantRepository;
    @Autowired private ProvisioningTaskRepository taskRepository;
    @Autowired private AuditLogRepository auditLogRepository;

    @MockitoBean
    private DiscordConnector discordConnector;

    @BeforeEach
    void setUp() {
        taskRepository.deleteAll();
        accessGrantRepository.deleteAll();
    }

    @Test
    void assignsRoleAndActivatesGrantWhenAllSafetyChecksPass() {
        Employee emp = saveEmployee("TN-JDA-1", "discord-u1", EmployeeStatus.PROVISIONING, 1L);
        AccessGrant grant = savePendingGrant(emp, "dev-role", null);
        ProvisioningTask task = saveAwaitingTask(emp, "dev-role", 1L);

        when(discordConnector.execute(any(), any(), any())).thenReturn(ConnectorOutcome.ok("discord-u1"));
        when(discordConnector.verifyEntitlementPresent(any(), any(), any())).thenReturn(true);

        var outcome = joinService.handleMemberJoin("guild-123", "discord-u1");
        assertThat(outcome).isEqualTo(DiscordGuildMemberJoinService.JoinProcessOutcome.ASSIGNED);

        assertThat(taskRepository.findById(task.getId()).orElseThrow().getStatus())
                .isEqualTo(ProvisioningTaskStatus.DONE);
        assertThat(accessGrantRepository.findById(grant.getId()).orElseThrow().getStatus())
                .isEqualTo(AccessGrantStatus.ACTIVE);
        assertThat(employeeRepository.findById(emp.getId()).orElseThrow().getStatus())
                .isEqualTo(EmployeeStatus.PROVISIONED);

        // Duplicate join is ignored safely
        assertThat(joinService.handleMemberJoin("guild-123", "discord-u1"))
                .isEqualTo(DiscordGuildMemberJoinService.JoinProcessOutcome.IGNORED);
    }

    @Test
    void rejectsRevokedAndAutoRevokingEmployeesAndIgnoresWrongGuildOrUnknownUser() {
        assertThat(joinService.handleMemberJoin("wrong-guild", "discord-u1"))
                .isEqualTo(DiscordGuildMemberJoinService.JoinProcessOutcome.IGNORED);
        assertThat(joinService.handleMemberJoin("guild-123", "unknown-discord"))
                .isEqualTo(DiscordGuildMemberJoinService.JoinProcessOutcome.IGNORED);

        Employee revoked = saveEmployee("TN-JDA-2", "discord-u2", EmployeeStatus.REVOKED, 1L);
        savePendingGrant(revoked, "dev-role", null);
        saveAwaitingTask(revoked, "dev-role", 1L);

        assertThat(joinService.handleMemberJoin("guild-123", "discord-u2"))
                .isEqualTo(DiscordGuildMemberJoinService.JoinProcessOutcome.REJECTED_REVOKED);
        verify(discordConnector, never()).execute(any(), any(), any());
    }

    @Test
    void rejectsExpiredInviteAndSupersededPlanAndRemoteVerificationFailure() {
        Employee expiredEmp = saveEmployee("TN-JDA-3", "discord-u3", EmployeeStatus.PROVISIONING, 1L);
        savePendingGrant(expiredEmp, "dev-role", Instant.now().minusSeconds(60));
        ProvisioningTask expiredTask = saveAwaitingTask(expiredEmp, "dev-role", 1L);

        assertThat(joinService.handleMemberJoin("guild-123", "discord-u3"))
                .isEqualTo(DiscordGuildMemberJoinService.JoinProcessOutcome.EXPIRED);
        assertThat(taskRepository.findById(expiredTask.getId()).orElseThrow().getStatus())
                .isEqualTo(ProvisioningTaskStatus.CANCELLED);

        Employee supersededEmp = saveEmployee("TN-JDA-4", "discord-u4", EmployeeStatus.PROVISIONING, 2L);
        savePendingGrant(supersededEmp, "dev-role", null);
        saveAwaitingTask(supersededEmp, "dev-role", 1L);
        assertThat(joinService.handleMemberJoin("guild-123", "discord-u4"))
                .isEqualTo(DiscordGuildMemberJoinService.JoinProcessOutcome.IGNORED);

        Employee unverifiedEmp = saveEmployee("TN-JDA-5", "discord-u5", EmployeeStatus.PROVISIONING, 1L);
        AccessGrant unverifiedGrant = savePendingGrant(unverifiedEmp, "dev-role", null);
        saveAwaitingTask(unverifiedEmp, "dev-role", 1L);
        when(discordConnector.execute(any(), any(), any())).thenReturn(ConnectorOutcome.ok("discord-u5"));
        when(discordConnector.verifyEntitlementPresent(any(), any(), any())).thenReturn(false);

        assertThat(joinService.handleMemberJoin("guild-123", "discord-u5"))
                .isEqualTo(DiscordGuildMemberJoinService.JoinProcessOutcome.FAILED);
        assertThat(accessGrantRepository.findById(unverifiedGrant.getId()).orElseThrow().getStatus())
                .isEqualTo(AccessGrantStatus.PENDING_USER);
    }

    @Test
    void handlesMissingGrantRevokedGrantRoleMismatchAndDiscordApiFailure() {
        // Missing grant (employee exists with discordId but no PENDING_USER grant)
        saveEmployee("TN-JDA-6", "discord-u6", EmployeeStatus.PROVISIONING, 1L);
        assertThat(joinService.handleMemberJoin("guild-123", "discord-u6"))
                .isEqualTo(DiscordGuildMemberJoinService.JoinProcessOutcome.IGNORED);

        // Revoked grant -> IGNORED
        Employee emp7 = saveEmployee("TN-JDA-7", "discord-u7", EmployeeStatus.PROVISIONING, 1L);
        AccessGrant revokedGrant = new AccessGrant();
        revokedGrant.setEmployee(emp7);
        revokedGrant.setTargetSystem(PolicyApp.DISCORD);
        revokedGrant.setEntitlementKey("dev-role");
        revokedGrant.setStatus(AccessGrantStatus.REVOKED);
        accessGrantRepository.save(revokedGrant);
        saveAwaitingTask(emp7, "dev-role", 1L);
        assertThat(joinService.handleMemberJoin("guild-123", "discord-u7"))
                .isEqualTo(DiscordGuildMemberJoinService.JoinProcessOutcome.IGNORED);

        // Incorrect role target (grant=ops-role, task=dev-role) -> IGNORED
        Employee emp8 = saveEmployee("TN-JDA-8", "discord-u8", EmployeeStatus.PROVISIONING, 1L);
        savePendingGrant(emp8, "ops-role", null);
        saveAwaitingTask(emp8, "dev-role", 1L);
        assertThat(joinService.handleMemberJoin("guild-123", "discord-u8"))
                .isEqualTo(DiscordGuildMemberJoinService.JoinProcessOutcome.IGNORED);

        // Discord API failure -> FAILED, grant stays PENDING_USER
        Employee emp9 = saveEmployee("TN-JDA-9", "discord-u9", EmployeeStatus.PROVISIONING, 1L);
        AccessGrant g9 = savePendingGrant(emp9, "dev-role", null);
        saveAwaitingTask(emp9, "dev-role", 1L);
        when(discordConnector.execute(any(), any(), any()))
                .thenReturn(ConnectorOutcome.permanentError("HTTP_403", "Missing Manage Roles"));
        assertThat(joinService.handleMemberJoin("guild-123", "discord-u9"))
                .isEqualTo(DiscordGuildMemberJoinService.JoinProcessOutcome.FAILED);
        assertThat(accessGrantRepository.findById(g9.getId()).orElseThrow().getStatus())
                .isEqualTo(AccessGrantStatus.PENDING_USER);
    }

    private Employee saveEmployee(String code, String discordId, EmployeeStatus status, Long planVersion) {
        Employee e = new Employee();
        e.setEmployeeCode(code);
        e.setName("Test " + code);
        e.setEmail(code.toLowerCase() + "@technova.dev");
        e.setDepartment("Engineering");
        e.setJobRole("Developer");
        e.setEmploymentType(EmploymentType.FULL_TIME);
        e.setDiscordId(discordId);
        e.setStatus(status);
        e.setPlanVersion(planVersion);
        return employeeRepository.save(e);
    }

    private AccessGrant savePendingGrant(Employee emp, String role, Instant expiresAt) {
        AccessGrant g = new AccessGrant();
        g.setEmployee(emp);
        g.setTargetSystem(PolicyApp.DISCORD);
        g.setEntitlementKey(role);
        g.setStatus(AccessGrantStatus.PENDING_USER);
        g.setExpiresAt(expiresAt);
        return accessGrantRepository.save(g);
    }

    private ProvisioningTask saveAwaitingTask(Employee emp, String role, Long planVersion) {
        ProvisioningTask t = new ProvisioningTask();
        t.setEmployee(emp);
        t.setTargetSystem(PolicyApp.DISCORD);
        t.setOperation(PolicyActionType.ASSIGN_ROLE);
        t.setEntitlementKey(role);
        t.setStatus(ProvisioningTaskStatus.AWAITING_USER);
        t.setPlanVersion(planVersion);
        t.setIdempotencyKey("emp:" + emp.getId() + ":v" + planVersion + ":DISCORD:ASSIGN_ROLE:" + role);
        return taskRepository.save(t);
    }
}
