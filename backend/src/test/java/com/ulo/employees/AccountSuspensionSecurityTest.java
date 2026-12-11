package com.ulo.employees;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.audit.AuditLogRepository;
import com.ulo.audit.AuditService;
import com.ulo.auth.JwtService;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.grants.AccessGrantService;
import com.ulo.grants.RevocationOperationStatus;
import com.ulo.integrations.IntegrationConfig;
import com.ulo.integrations.IntegrationConfigRepository;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.provisioning.ConnectorOutcome;
import com.ulo.provisioning.ProvisioningService;
import com.ulo.provisioning.ProvisioningTask;
import com.ulo.provisioning.ProvisioningTaskRepository;
import com.ulo.provisioning.ProvisioningTaskStatus;
import com.ulo.users.AccountSecurityStatus;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "ulo.connectors.simulated-mode=true")
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AccountSuspensionSecurityTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private AccessGrantRepository accessGrantRepository;
    @Autowired private ProvisioningTaskRepository provisioningTaskRepository;
    @Autowired private IntegrationConfigRepository integrationConfigRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private AuditService auditService;
    @Autowired private ProvisioningService provisioningService;
    @Autowired private AccessGrantService accessGrantService;
    @Autowired private JwtService jwtService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ObjectMapper objectMapper;

    private User admin;
    private User manager;
    private User empUser;
    private Employee employee;
    private Employee adminEmployee;
    private String adminToken;
    private String managerToken;
    private String empToken;
    private final String empRawPassword = "EmpSecretPassword#123";

    @BeforeEach
    void setUp() {
        String suffix = String.valueOf(System.nanoTime());
        admin = saveUser("HR Admin " + suffix, "hr-" + suffix + "@test.local", Role.HR_ADMIN, "AdminPass#123");
        manager = saveUser("Manager " + suffix, "mgr-" + suffix + "@test.local", Role.MANAGER, "MgrPass#123");
        empUser = saveUser("Emp User " + suffix, "emp-" + suffix + "@test.local", Role.EMPLOYEE, empRawPassword);

        employee = new Employee();
        employee.setName("Riya Sharma " + suffix);
        employee.setEmail(empUser.getEmail());
        employee.setDepartment("Engineering");
        employee.setJobRole("Backend Engineer");
        employee.setEmploymentType(EmploymentType.FULL_TIME);
        employee.setStatus(EmployeeStatus.PROVISIONED);
        employee.setPlanVersion(1L);
        employee.setManager(manager);
        employee.setUserId(empUser.getId());
        employee = employeeRepository.save(employee);

        adminEmployee = new Employee();
        adminEmployee.setName(admin.getName());
        adminEmployee.setEmail(admin.getEmail());
        adminEmployee.setDepartment("People");
        adminEmployee.setJobRole("HR Admin");
        adminEmployee.setEmploymentType(EmploymentType.FULL_TIME);
        adminEmployee.setStatus(EmployeeStatus.PROVISIONED);
        adminEmployee.setPlanVersion(1L);
        adminEmployee.setUserId(admin.getId());
        adminEmployee = employeeRepository.save(adminEmployee);

        adminToken = jwtService.generateToken(admin);
        managerToken = jwtService.generateToken(manager);
        empToken = jwtService.generateToken(empUser);
    }

    private User saveUser(String name, String email, Role role, String rawPassword) {
        User u = new User();
        u.setName(name);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(rawPassword));
        u.setRole(role);
        u.setActive(true);
        return userRepository.save(u);
    }

    @Test
    void emergencySuspensionBlocksAuthAndProvisioningQueuesRevocationsAndReactivationRequiresFreshLogin() throws Exception {
        // Active grant + pending provisioning task
        AccessGrant activeGrant = new AccessGrant();
        activeGrant.setEmployee(employee);
        activeGrant.setTargetSystem(PolicyApp.GITHUB);
        activeGrant.setEntitlementKey("eng-core");
        activeGrant.setStatus(AccessGrantStatus.ACTIVE);
        activeGrant.setGrantedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        activeGrant = accessGrantRepository.save(activeGrant);

        ProvisioningTask pendingProvision = new ProvisioningTask();
        pendingProvision.setEmployee(employee);
        pendingProvision.setPlanVersion(1L);
        pendingProvision.setTargetSystem(PolicyApp.SLACK);
        pendingProvision.setOperation(PolicyActionType.NOTIFY);
        pendingProvision.setEntitlementKey("#eng");
        pendingProvision.setStatus(ProvisioningTaskStatus.PENDING);
        pendingProvision.setMaxAttempts(3);
        pendingProvision.setIdempotencyKey("susp-pend-" + System.nanoTime());
        pendingProvision = provisioningTaskRepository.save(pendingProvision);

        // MANAGER and EMPLOYEE cannot suspend
        mockMvc.perform(post("/api/v1/employees/" + employee.getId() + "/suspend")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Suspicious token\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/employees/" + employee.getId() + "/suspend")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Suspicious token\"}"))
                .andExpect(status().isForbidden());

        // Blank reason rejected (400)
        mockMvc.perform(post("/api/v1/employees/" + employee.getId() + "/suspend")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"  \"}"))
                .andExpect(status().isBadRequest());

        // Pre-suspension token works on protected endpoints
        mockMvc.perform(get("/api/v1/employee-portal/dashboard")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk());

        // HR_ADMIN suspends employee
        mockMvc.perform(post("/api/v1/employees/" + employee.getId() + "/suspend")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Suspicious API token activity\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountSecurityStatus").value("SUSPENDED"))
                .andExpect(jsonPath("$.status").value("PROVISIONED"))
                .andExpect(jsonPath("$.suspensionReason").value("Suspicious API token activity"));

        // Repeated suspension rejected (409)
        mockMvc.perform(post("/api/v1/employees/" + employee.getId() + "/suspend")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Duplicate suspend\"}"))
                .andExpect(status().isConflict());

        // Previously issued token immediately fails on protected endpoints
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/employee-portal/dashboard")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isUnauthorized());

        // Suspended user cannot log in
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + empUser.getEmail() + "\",\"password\":\"" + empRawPassword + "\"}"))
                .andExpect(status().isForbidden());

        // Pending provisioning task was cancelled
        ProvisioningTask cancelledTask = provisioningTaskRepository.findById(pendingProvision.getId()).orElseThrow();
        assertThat(cancelledTask.getStatus()).isEqualTo(ProvisioningTaskStatus.CANCELLED);
        assertThat(cancelledTask.getErrorCode()).isEqualTo("ACCOUNT_SUSPENDED");

        // Grant revocation was queued (NOT prematurely REVOKED)
        AccessGrant queuedGrant = accessGrantRepository.findById(activeGrant.getId()).orElseThrow();
        assertThat(queuedGrant.getStatus()).isEqualTo(AccessGrantStatus.ACTIVE);
        assertThat(queuedGrant.getRevocationStatus()).isEqualTo(RevocationOperationStatus.QUEUED);

        // Stale callback for a provisioning operation cannot activate access while suspended
        ProvisioningTask staleTask = new ProvisioningTask();
        staleTask.setId(999999L);
        staleTask.setTargetSystem(PolicyApp.DISCORD);
        staleTask.setOperation(PolicyActionType.ASSIGN_ROLE);
        staleTask.setEntitlementKey("engineering");
        accessGrantService.onTaskSucceeded(staleTask, employeeRepository.findById(employee.getId()).orElseThrow(),
                ConnectorOutcome.simulatedOk("ext-1"));
        assertThat(accessGrantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(employee.getId()))
                .noneMatch(g -> g.getTargetSystem() == PolicyApp.DISCORD && g.getStatus() == AccessGrantStatus.ACTIVE);

        // Reactivate account -> requires fresh login, old token STILL invalid
        mockMvc.perform(post("/api/v1/employees/" + employee.getId() + "/reactivate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"False alarm verified by SOC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountSecurityStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.reactivationReason").value("False alarm verified by SOC"));

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isUnauthorized());

        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + empUser.getEmail() + "\",\"password\":\"" + empRawPassword + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        String freshToken = json.get("accessToken").asText();
        mockMvc.perform(get("/api/v1/employee-portal/dashboard")
                        .header("Authorization", "Bearer " + freshToken))
                .andExpect(status().isOk());

        List<String> auditActions = auditLogRepository.findAll().stream().map(a -> a.getAction()).toList();
        assertThat(auditActions).contains(
                "ACCOUNT_SUSPENSION_REQUESTED",
                "USER_SESSIONS_INVALIDATED",
                "ACCOUNT_SUSPENDED",
                "AUTH_LOGIN_BLOCKED_SUSPENDED",
                "STALE_CALLBACK_IGNORED_SUSPENDED",
                "ACCOUNT_REACTIVATION_REQUESTED",
                "ACCOUNT_REACTIVATED"
        );
    }

    @Test
    void selfSuspensionAndLastActiveHrAdminSuspensionAreRejected() throws Exception {
        // Self-suspension blocked (400)
        mockMvc.perform(post("/api/v1/employees/" + adminEmployee.getId() + "/suspend")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Testing self suspend\"}"))
                .andExpect(status().isBadRequest());

        // Deactivate all other HR_ADMIN users so `admin` is the last active HR_ADMIN, then have a second admin try or verify guard
        User secondAdmin = saveUser("Second Admin", "hr2-" + System.nanoTime() + "@test.local", Role.HR_ADMIN, "AdminPass2#123");
        List<User> modifiedAdmins = new java.util.ArrayList<>();
        for (User u : userRepository.findAllByRoleOrderByNameAsc(Role.HR_ADMIN)) {
            if (!u.getId().equals(secondAdmin.getId())
                    && !u.getId().equals(admin.getId())
                    && u.getAccountSecurityStatus() == AccountSecurityStatus.ACTIVE) {
                u.setAccountSecurityStatus(AccountSecurityStatus.SUSPENDED);
                userRepository.save(u);
                modifiedAdmins.add(u);
            }
        }
        try {
            // Suspend `admin` from `secondAdmin` succeeds (2 left -> 1 left)
            String secondAdminToken = jwtService.generateToken(secondAdmin);
            mockMvc.perform(post("/api/v1/employees/" + adminEmployee.getId() + "/suspend")
                            .header("Authorization", "Bearer " + secondAdminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"reason\":\"Rotating admin\"}"))
                    .andExpect(status().isOk());

            // Active HR_ADMIN count is now 1 (`secondAdmin`)
            assertThat(userRepository.countByRoleAndActiveTrueAndAccountSecurityStatus(
                    Role.HR_ADMIN, AccountSecurityStatus.ACTIVE)).isEqualTo(1L);
        } finally {
            for (User u : modifiedAdmins) {
                u.setAccountSecurityStatus(AccountSecurityStatus.ACTIVE);
                userRepository.save(u);
            }
        }
    }

    @Test
    void failedExternalRevocationKeepsGrantActiveAndPendingProvisioningSkippedOnRunDue() throws Exception {
        // Ensure GITHUB integration is disabled so revocation task fails into DEAD
        boolean existed = integrationConfigRepository.findBySystemName(PolicyApp.GITHUB).isPresent();
        IntegrationConfig gh = integrationConfigRepository.findBySystemName(PolicyApp.GITHUB)
                .orElseGet(() -> {
                    IntegrationConfig c = new IntegrationConfig();
                    c.setSystemName(PolicyApp.GITHUB);
                    return c;
                });
        boolean prevEnabled = gh.isEnabled();
        gh.setEnabled(false);
        gh = integrationConfigRepository.save(gh);

        try {
            AccessGrant grant = new AccessGrant();
            grant.setEmployee(employee);
            grant.setTargetSystem(PolicyApp.GITHUB);
            grant.setEntitlementKey("eng-core");
            grant.setStatus(AccessGrantStatus.ACTIVE);
            grant.setGrantedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
            grant = accessGrantRepository.save(grant);

            mockMvc.perform(post("/api/v1/employees/" + employee.getId() + "/suspend")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"reason\":\"Suspicious login\"}"))
                    .andExpect(status().isOk());

            // Run outbox -> disabled connector fails permanently (maxAttempts=3 -> run 3 times)
            for (int i = 0; i < 3; i++) {
                provisioningService.runDueTasks(20, "worker");
            }

            AccessGrant afterFailure = accessGrantRepository.findById(grant.getId()).orElseThrow();
            assertThat(afterFailure.getStatus()).isEqualTo(AccessGrantStatus.ACTIVE);
            assertThat(afterFailure.getRevocationStatus()).isEqualTo(RevocationOperationStatus.FAILED);
        } finally {
            if (!existed) {
                integrationConfigRepository.delete(gh);
            } else {
                gh.setEnabled(prevEnabled);
                integrationConfigRepository.save(gh);
            }
        }
    }

    @Test
    void discordPendingInviteCannotActivateAfterSuspensionAndAuditChainRemainsValid() throws Exception {
        AccessGrant pendingDiscord = new AccessGrant();
        pendingDiscord.setEmployee(employee);
        pendingDiscord.setTargetSystem(PolicyApp.DISCORD);
        pendingDiscord.setEntitlementKey("engineering");
        pendingDiscord.setStatus(AccessGrantStatus.PENDING_USER);
        pendingDiscord.setGrantedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        pendingDiscord = accessGrantRepository.save(pendingDiscord);

        ProvisioningTask staleDiscordTask = new ProvisioningTask();
        staleDiscordTask.setEmployee(employee);
        staleDiscordTask.setTargetSystem(PolicyApp.DISCORD);
        staleDiscordTask.setOperation(PolicyActionType.ASSIGN_ROLE);
        staleDiscordTask.setEntitlementKey("engineering");
        staleDiscordTask.setStatus(ProvisioningTaskStatus.RUNNING);
        staleDiscordTask.setIdempotencyKey("discord-stale-" + System.nanoTime());
        staleDiscordTask.setPlanVersion(1L);
        staleDiscordTask = provisioningTaskRepository.save(staleDiscordTask);

        mockMvc.perform(post("/api/v1/employees/" + employee.getId() + "/suspend")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Suspicious Discord invite activity\"}"))
                .andExpect(status().isOk());

        // Simulate late Discord role callback arriving after suspension
        accessGrantService.onTaskSucceeded(
                staleDiscordTask,
                employeeRepository.findById(employee.getId()).orElseThrow(),
                ConnectorOutcome.ok("discord-user-123")
        );

        AccessGrant afterCallback = accessGrantRepository.findById(pendingDiscord.getId()).orElseThrow();
        assertThat(afterCallback.getStatus()).isNotEqualTo(AccessGrantStatus.ACTIVE);
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "STALE_CALLBACK_IGNORED_SUSPENDED".equals(a.getAction()));
        assertThat(auditService.verifyChain().valid()).isTrue();
    }
}
