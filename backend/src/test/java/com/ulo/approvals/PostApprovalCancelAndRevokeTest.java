package com.ulo.approvals;

import com.ulo.audit.AuditLogRepository;
import com.ulo.auth.JwtService;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.grants.RevocationOperationStatus;
import com.ulo.policies.PolicyAction;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.policies.PolicySimulationResponse;
import com.ulo.policies.PolicyTrigger;
import com.ulo.provisioning.ConnectorOutcome;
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
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "ulo.connectors.simulated-mode=true")
@AutoConfigureMockMvc
@ActiveProfiles("local")
class PostApprovalCancelAndRevokeTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private ApprovalRequestRepository approvalRequestRepository;
    @Autowired private ProvisioningTaskRepository provisioningTaskRepository;
    @Autowired private AccessGrantRepository accessGrantRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private ProvisioningService provisioningService;
    @Autowired private JwtService jwtService;
    @Autowired private PasswordEncoder passwordEncoder;

    private User admin;
    private User managerA;
    private User managerB;
    private User employeeUser;
    private Employee emp;
    private String adminToken;
    private String managerAToken;
    private String managerBToken;
    private String employeeToken;

    @BeforeEach
    void setUp() {
        String suffix = String.valueOf(System.nanoTime());
        admin = saveUser("HR Admin " + suffix, "hr-" + suffix + "@test.local", Role.HR_ADMIN);
        managerA = saveUser("Manager A " + suffix, "mgra-" + suffix + "@test.local", Role.MANAGER);
        managerB = saveUser("Manager B " + suffix, "mgrb-" + suffix + "@test.local", Role.MANAGER);
        employeeUser = saveUser("Employee " + suffix, "emp-" + suffix + "@test.local", Role.EMPLOYEE);

        emp = new Employee();
        emp.setName("Ananya Rao " + suffix);
        emp.setEmail("ananya-" + suffix + "@technova.example");
        emp.setDepartment("Engineering");
        emp.setJobRole("Software Engineer");
        emp.setEmploymentType(EmploymentType.FULL_TIME);
        emp.setStatus(EmployeeStatus.PROVISIONING);
        emp.setPlanVersion(1L);
        emp.setManager(managerA);
        emp.setUserId(employeeUser.getId());
        emp = employeeRepository.save(emp);

        adminToken = jwtService.generateToken(admin);
        managerAToken = jwtService.generateToken(managerA);
        managerBToken = jwtService.generateToken(managerB);
        employeeToken = jwtService.generateToken(employeeUser);
    }

    private User saveUser(String name, String email, Role role) {
        User u = new User();
        u.setName(name);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("SecretPass123!"));
        u.setRole(role);
        u.setActive(true);
        return userRepository.save(u);
    }

    private ApprovalRequest createApprovedRequestWithTask(ProvisioningTaskStatus taskStatus) {
        ApprovalRequest req = new ApprovalRequest();
        req.setEmployee(emp);
        req.setRequestedByUser(admin);
        req.setApproverUser(managerA);
        req.setLifecycleAction(PolicyTrigger.JOINER);
        req.setStatus(ApprovalStatus.APPROVED);
        req.setPlanVersion(1L);
        req.setPlanJson("{\"matchedPolicies\":[],\"unmatchedPolicies\":[],\"actions\":[{\"app\":\"GITHUB\",\"type\":\"ADD_TO_TEAM\",\"params\":{\"teamSlug\":\"eng-core\"},\"sourcePolicyIds\":[]}],\"requiresApproval\":true,\"defaultExpiryDays\":90,\"warnings\":[]}");
        req.setDecidedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        req.setExpiresAt(Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MICROS));
        req = approvalRequestRepository.save(req);

        ProvisioningTask task = new ProvisioningTask();
        task.setEmployee(emp);
        task.setApprovalRequest(req);
        task.setPlanVersion(1L);
        task.setTargetSystem(PolicyApp.GITHUB);
        task.setOperation(PolicyActionType.ADD_TO_TEAM);
        task.setEntitlementKey("eng-core");
        task.setStatus(taskStatus);
        task.setMaxAttempts(3);
        task.setIdempotencyKey("test-task-" + req.getId() + "-" + System.nanoTime());
        provisioningTaskRepository.save(task);
        return req;
    }

    @Test
    void approvedRequestWithPendingTaskCanBeCancelledAndWorkerSkipsIt() throws Exception {
        ApprovalRequest req = createApprovedRequestWithTask(ProvisioningTaskStatus.PENDING);

        mockMvc.perform(get("/api/v1/approvals/" + req.getId())
                        .header("Authorization", "Bearer " + managerAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provisioningStatus").value("PENDING"))
                .andExpect(jsonPath("$.availableActions", hasItem("CANCEL_APPROVAL")));

        mockMvc.perform(post("/api/v1/approvals/" + req.getId() + "/cancel")
                        .header("Authorization", "Bearer " + managerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Role start delayed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.provisioningStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.availableActions").isEmpty());

        // Idempotent repeat returns CANCELLED cleanly
        mockMvc.perform(post("/api/v1/approvals/" + req.getId() + "/cancel")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Repeat cancel\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        List<ProvisioningTask> tasks = provisioningTaskRepository.findAllByApprovalRequestId(req.getId());
        assertThat(tasks).hasSize(1);
        assertThat(tasks.get(0).getStatus()).isEqualTo(ProvisioningTaskStatus.CANCELLED);

        // Worker must not execute or activate any grant
        int executed = provisioningService.runDueTasks(20, "worker");
        assertThat(executed).isZero();
        assertThat(accessGrantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(emp.getId())).isEmpty();

        Employee updatedEmp = employeeRepository.findById(emp.getId()).orElseThrow();
        assertThat(updatedEmp.getStatus()).isEqualTo(EmployeeStatus.DRAFT);

        assertThat(auditLogRepository.findAll().stream()
                .anyMatch(a -> "APPROVAL_POST_APPROVAL_CANCELLED".equals(a.getAction()))).isTrue();
    }

    @Test
    void approvedRequestWithRunningTaskCannotBeCancelled() throws Exception {
        ApprovalRequest req = createApprovedRequestWithTask(ProvisioningTaskStatus.RUNNING);

        mockMvc.perform(get("/api/v1/approvals/" + req.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provisioningStatus").value("RUNNING"))
                .andExpect(jsonPath("$.availableActions", hasItem("PROVISIONING_RUNNING")));

        mockMvc.perform(post("/api/v1/approvals/" + req.getId() + "/cancel")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Try cancel while running\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void approvedRequestWithActiveGrantExposesRevokeAndEnforcesScopeAndRemoteVerification() throws Exception {
        ApprovalRequest req = createApprovedRequestWithTask(ProvisioningTaskStatus.DONE);
        emp.setStatus(EmployeeStatus.PROVISIONED);
        employeeRepository.save(emp);

        AccessGrant grant = new AccessGrant();
        grant.setEmployee(emp);
        grant.setTargetSystem(PolicyApp.GITHUB);
        grant.setEntitlementKey("eng-core");
        grant.setStatus(AccessGrantStatus.ACTIVE);
        grant.setGrantedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        grant = accessGrantRepository.save(grant);

        // Cancel is blocked once active
        mockMvc.perform(post("/api/v1/approvals/" + req.getId() + "/cancel")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Should use revoke\"}"))
                .andExpect(status().isConflict());

        // Approval detail exposes REVOKE_ACCESS
        mockMvc.perform(get("/api/v1/approvals/" + req.getId())
                        .header("Authorization", "Bearer " + managerAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableActions", hasItem("REVOKE_ACCESS")))
                .andExpect(jsonPath("$.linkedGrants[0].id").value(grant.getId()));

        // Out-of-scope manager and EMPLOYEE are forbidden
        mockMvc.perform(post("/api/v1/grants/" + grant.getId() + "/revoke")
                        .header("Authorization", "Bearer " + managerBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Out of scope\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/grants/" + grant.getId() + "/revoke")
                        .header("Authorization", "Bearer " + employeeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Employee cannot use admin revoke\"}"))
                .andExpect(status().isForbidden());

        // In-scope manager revokes -> QUEUED, NOT yet REVOKED
        mockMvc.perform(post("/api/v1/grants/" + grant.getId() + "/revoke")
                        .header("Authorization", "Bearer " + managerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Project ended\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.revocationStatus").value("QUEUED"));

        // Run outbox -> remote absence verified -> REVOKED; employee remains PROVISIONED (not LEAVER)
        provisioningService.runDueTasks(20, "worker");

        AccessGrant revoked = accessGrantRepository.findById(grant.getId()).orElseThrow();
        assertThat(revoked.getStatus()).isEqualTo(AccessGrantStatus.REVOKED);
        assertThat(revoked.getRevocationStatus()).isEqualTo(RevocationOperationStatus.COMPLETED);

        Employee refreshedEmp = employeeRepository.findById(emp.getId()).orElseThrow();
        assertThat(refreshedEmp.getStatus()).isEqualTo(EmployeeStatus.PROVISIONED);
    }

    @Test
    void pendingUserInvitationCanBeInvalidatedAndStaleCallbackIgnored() throws Exception {
        ApprovalRequest req = createApprovedRequestWithTask(ProvisioningTaskStatus.DONE);
        ProvisioningTask task = provisioningTaskRepository.findAllByApprovalRequestId(req.getId()).get(0);

        AccessGrant pendingGrant = new AccessGrant();
        pendingGrant.setEmployee(emp);
        pendingGrant.setTargetSystem(PolicyApp.GITHUB);
        pendingGrant.setEntitlementKey("eng-core");
        pendingGrant.setStatus(AccessGrantStatus.PENDING_USER);
        pendingGrant.setGrantedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        pendingGrant = accessGrantRepository.save(pendingGrant);

        mockMvc.perform(post("/api/v1/approvals/" + req.getId() + "/cancel")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Invalidate pending invite\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        provisioningService.runDueTasks(20, "worker");
        AccessGrant updatedGrant = accessGrantRepository.findById(pendingGrant.getId()).orElseThrow();
        assertThat(updatedGrant.getStatus()).isEqualTo(AccessGrantStatus.REVOKED);

        // Late callback on cancelled approval cannot revive grant
        task.setApprovalRequest(approvalRequestRepository.findById(req.getId()).orElseThrow());
        provisioningService.runDueTasks(20, "worker");
        assertThat(accessGrantRepository.findById(pendingGrant.getId()).orElseThrow().getStatus())
                .isEqualTo(AccessGrantStatus.REVOKED);
        assertThat(auditLogRepository.findAll().stream()
                .anyMatch(a -> "PENDING_USER_INVITATION_INVALIDATED".equals(a.getAction()))).isTrue();
    }
}
