package com.ulo.features;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import com.ulo.approvals.ApprovalRequest;
import com.ulo.approvals.ApprovalRequestRepository;
import com.ulo.approvals.ApprovalStatus;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantService;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.grants.RevocationOperationStatus;
import com.ulo.notifications.NotificationRepository;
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
import com.ulo.provisioning.ProvisioningTask;
import com.ulo.provisioning.ProvisioningTaskRepository;
import com.ulo.provisioning.ProvisioningTaskStatus;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AccessLifecyclePhase2Test {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private AccessGrantRepository accessGrantRepository;

    @Autowired
    private ApprovalRequestRepository approvalRequestRepository;

    @Autowired
    private ProvisioningTaskRepository provisioningTaskRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private PolicyRepository policyRepository;

    @Autowired
    private AccessGrantService accessGrantService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User ensureUser(String email, String name, Role role) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            User u = new User();
            u.setEmail(email);
            u.setName(name);
            u.setRole(role);
            u.setActive(true);
            u.setPasswordHash(passwordEncoder.encode("Phase2Pass@123"));
            return userRepository.save(u);
        });
    }

    private Employee ensureEmployee(String code, String name, String email, User manager, Long userId) {
        return employeeRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            Employee e = new Employee();
            e.setEmployeeCode(code);
            e.setName(name);
            e.setEmail(email);
            e.setDepartment("Engineering");
            e.setJobRole("Software Engineer");
            e.setEmploymentType(EmploymentType.FULL_TIME);
            e.setLocation("Bengaluru");
            e.setStatus(EmployeeStatus.PROVISIONED);
            e.setManager(manager);
            e.setUserId(userId);
            return employeeRepository.save(e);
        });
    }

    private String login(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Phase2Pass@123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void employeeWithdrawsPendingRequestIdempotentlyAndBlocksStaleApproval() throws Exception {
        User mgr = ensureUser("p2-mgr1@technova.example", "P2 Mgr 1", Role.MANAGER);
        User emp1User = ensureUser("p2-emp1@technova.example", "P2 Emp 1", Role.EMPLOYEE);
        User emp2User = ensureUser("p2-emp2@technova.example", "P2 Emp 2", Role.EMPLOYEE);
        ensureEmployee("P2-EMP-1", "P2 Emp 1", "p2-emp1@technova.example", mgr, emp1User.getId());
        ensureEmployee("P2-EMP-2", "P2 Emp 2", "p2-emp2@technova.example", mgr, emp2User.getId());

        String emp1Token = login("p2-emp1@technova.example");
        String emp2Token = login("p2-emp2@technova.example");
        String mgrToken = login("p2-mgr1@technova.example");

        MvcResult created = mockMvc.perform(post("/api/v1/employee-portal/requests")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetSystem\":\"GITHUB\",\"entitlementKey\":\"p2-withdraw-team\",\"reason\":\"Need repo access\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long reqId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();

        // Cross-employee withdrawal is forbidden
        mockMvc.perform(post("/api/v1/employee-portal/requests/" + reqId + "/withdraw")
                        .header("Authorization", "Bearer " + emp2Token))
                .andExpect(status().isForbidden());

        // Owner withdraws -> WITHDRAWN
        mockMvc.perform(post("/api/v1/employee-portal/requests/" + reqId + "/withdraw")
                        .header("Authorization", "Bearer " + emp1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WITHDRAWN"));

        // Repeated withdrawal -> idempotent
        mockMvc.perform(post("/api/v1/employee-portal/requests/" + reqId + "/withdraw")
                        .header("Authorization", "Bearer " + emp1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WITHDRAWN"));

        // Manager cannot approve withdrawn request
        mockMvc.perform(post("/api/v1/approvals/" + reqId + "/approve")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Late approval\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void employeeDeclinesApprovedBeforeProvisioningAndGuardsRunningTask() throws Exception {
        User mgr = ensureUser("p2-mgr2@technova.example", "P2 Mgr 2", Role.MANAGER);
        User empUser = ensureUser("p2-emp3@technova.example", "P2 Emp 3", Role.EMPLOYEE);
        Employee emp = ensureEmployee("P2-EMP-3", "P2 Emp 3", "p2-emp3@technova.example", mgr, empUser.getId());
        String empToken = login("p2-emp3@technova.example");

        ApprovalRequest approvedReq = new ApprovalRequest();
        approvedReq.setEmployee(emp);
        approvedReq.setRequestedByUser(empUser);
        approvedReq.setApproverUser(mgr);
        approvedReq.setLifecycleAction(PolicyTrigger.MOVER);
        approvedReq.setStatus(ApprovalStatus.APPROVED);
        approvedReq.setPlanVersion(1L);
        approvedReq = approvalRequestRepository.save(approvedReq);

        ProvisioningTask pendingTask = new ProvisioningTask();
        pendingTask.setEmployee(emp);
        pendingTask.setApprovalRequest(approvedReq);
        pendingTask.setTargetSystem(PolicyApp.DISCORD);
        pendingTask.setOperation(PolicyActionType.ASSIGN_ROLE);
        pendingTask.setEntitlementKey("p2-decline-role");
        pendingTask.setPlanVersion(1L);
        pendingTask.setIdempotencyKey("p2-decline-task-" + approvedReq.getId());
        pendingTask.setStatus(ProvisioningTaskStatus.PENDING);
        pendingTask = provisioningTaskRepository.save(pendingTask);

        mockMvc.perform(post("/api/v1/employee-portal/requests/" + approvedReq.getId() + "/decline")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DECLINED"));

        ProvisioningTask updatedTask = provisioningTaskRepository.findById(pendingTask.getId()).orElseThrow();
        assertThat(updatedTask.getStatus()).isEqualTo(ProvisioningTaskStatus.CANCELLED);

        // Running task cannot be declined
        ApprovalRequest runningReq = new ApprovalRequest();
        runningReq.setEmployee(emp);
        runningReq.setRequestedByUser(empUser);
        runningReq.setApproverUser(mgr);
        runningReq.setLifecycleAction(PolicyTrigger.MOVER);
        runningReq.setStatus(ApprovalStatus.APPROVED);
        runningReq.setPlanVersion(2L);
        runningReq = approvalRequestRepository.save(runningReq);

        ProvisioningTask runningTask = new ProvisioningTask();
        runningTask.setEmployee(emp);
        runningTask.setApprovalRequest(runningReq);
        runningTask.setTargetSystem(PolicyApp.GITHUB);
        runningTask.setOperation(PolicyActionType.ADD_TO_TEAM);
        runningTask.setEntitlementKey("p2-running-team");
        runningTask.setPlanVersion(2L);
        runningTask.setIdempotencyKey("p2-running-task-" + runningReq.getId());
        runningTask.setStatus(ProvisioningTaskStatus.RUNNING);
        provisioningTaskRepository.save(runningTask);

        mockMvc.perform(post("/api/v1/employee-portal/requests/" + runningReq.getId() + "/decline")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isConflict());
    }

    @Test
    void employeeManagerAndHrAdminRevocationEnforcesScopeIdempotencyAndOutbox() throws Exception {
        User hr = ensureUser("p2-hr@technova.example", "P2 HR", Role.HR_ADMIN);
        User mgrA = ensureUser("p2-mgrA@technova.example", "P2 Mgr A", Role.MANAGER);
        User mgrB = ensureUser("p2-mgrB@technova.example", "P2 Mgr B", Role.MANAGER);
        User empAUser = ensureUser("p2-empA@technova.example", "P2 Emp A", Role.EMPLOYEE);
        User empBUser = ensureUser("p2-empB@technova.example", "P2 Emp B", Role.EMPLOYEE);

        Employee empA = ensureEmployee("P2-EMP-A", "P2 Emp A", "p2-empA@technova.example", mgrA, empAUser.getId());
        Employee empB = ensureEmployee("P2-EMP-B", "P2 Emp B", "p2-empB@technova.example", mgrB, empBUser.getId());

        AccessGrant grantSelf = new AccessGrant();
        grantSelf.setEmployee(empA);
        grantSelf.setTargetSystem(PolicyApp.GITHUB);
        grantSelf.setEntitlementKey("p2-self-team");
        grantSelf.setStatus(AccessGrantStatus.ACTIVE);
        grantSelf.setGrantedAt(Instant.now());
        grantSelf = accessGrantRepository.save(grantSelf);

        AccessGrant grantMgr = new AccessGrant();
        grantMgr.setEmployee(empA);
        grantMgr.setTargetSystem(PolicyApp.DISCORD);
        grantMgr.setEntitlementKey("p2-mgr-role");
        grantMgr.setStatus(AccessGrantStatus.ACTIVE);
        grantMgr.setGrantedAt(Instant.now());
        grantMgr = accessGrantRepository.save(grantMgr);

        AccessGrant grantHr = new AccessGrant();
        grantHr.setEmployee(empB);
        grantHr.setTargetSystem(PolicyApp.SLACK);
        grantHr.setEntitlementKey("p2-hr-channel");
        grantHr.setStatus(AccessGrantStatus.ACTIVE);
        grantHr.setGrantedAt(Instant.now());
        grantHr = accessGrantRepository.save(grantHr);

        String empAToken = login("p2-empA@technova.example");
        String empBToken = login("p2-empB@technova.example");
        String mgrAToken = login("p2-mgrA@technova.example");
        String mgrBToken = login("p2-mgrB@technova.example");
        String hrToken = login("p2-hr@technova.example");

        // Employee cannot call admin revoke endpoint
        mockMvc.perform(post("/api/v1/grants/" + grantSelf.getId() + "/revoke")
                        .header("Authorization", "Bearer " + empAToken))
                .andExpect(status().isForbidden());

        // Employee cannot remove another employee's grant
        mockMvc.perform(post("/api/v1/employee-portal/access/" + grantHr.getId() + "/remove")
                        .header("Authorization", "Bearer " + empAToken))
                .andExpect(status().isForbidden());

        // Employee initiates self removal -> QUEUED, status remains ACTIVE until verified completion
        mockMvc.perform(post("/api/v1/employee-portal/access/" + grantSelf.getId() + "/remove")
                        .header("Authorization", "Bearer " + empAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"No longer on project\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.revocationStatus").value("QUEUED"))
                .andExpect(jsonPath("$.revocationInitiatorType").value("EMPLOYEE_REQUESTED_REMOVAL"))
                .andExpect(jsonPath("$.revocationTaskId").isNumber());

        // Duplicate employee removal request is idempotent (no duplicate task)
        List<ProvisioningTask> tasksBeforeDup = provisioningTaskRepository.findAllByEmployeeIdOrderByCreatedAtDesc(empA.getId());
        mockMvc.perform(post("/api/v1/employee-portal/access/" + grantSelf.getId() + "/remove")
                        .header("Authorization", "Bearer " + empAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revocationStatus").value("QUEUED"));
        List<ProvisioningTask> tasksAfterDup = provisioningTaskRepository.findAllByEmployeeIdOrderByCreatedAtDesc(empA.getId());
        assertThat(tasksAfterDup.size()).isEqualTo(tasksBeforeDup.size());

        // Manager B cannot revoke Manager A's employee grant (cross-scope 403)
        mockMvc.perform(post("/api/v1/grants/" + grantMgr.getId() + "/revoke")
                        .header("Authorization", "Bearer " + mgrBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Cross scope test\"}"))
                .andExpect(status().isForbidden());

        // Manager A revokes own team employee grant -> QUEUED, MANAGER_INITIATED_REVOCATION
        mockMvc.perform(post("/api/v1/grants/" + grantMgr.getId() + "/revoke")
                        .header("Authorization", "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Role change\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.revocationStatus").value("QUEUED"))
                .andExpect(jsonPath("$.revocationInitiatorType").value("MANAGER_INITIATED_REVOCATION"))
                .andExpect(jsonPath("$.revocationRequestedByUserId").value(mgrA.getId()));

        // HR_ADMIN revokes across organization -> QUEUED, HR_ADMIN_INITIATED_REVOCATION
        mockMvc.perform(post("/api/v1/grants/" + grantHr.getId() + "/revoke")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Security audit cleanup\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.revocationStatus").value("QUEUED"))
                .andExpect(jsonPath("$.revocationInitiatorType").value("HR_ADMIN_INITIATED_REVOCATION"))
                .andExpect(jsonPath("$.revocationRequestedByUserId").value(hr.getId()));

        // Employee B received notification of HR revocation; Employee A received notification of Manager revocation
        assertThat(notificationRepository.countByRecipientUserIdAndReadFalse(empAUser.getId())).isGreaterThanOrEqualTo(1);
        assertThat(notificationRepository.countByRecipientUserIdAndReadFalse(empBUser.getId())).isGreaterThanOrEqualTo(1);

        // Employee B cannot remove grant already queued (idempotent return)
        mockMvc.perform(post("/api/v1/employee-portal/access/" + grantHr.getId() + "/remove")
                        .header("Authorization", "Bearer " + empBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revocationStatus").value("QUEUED"));
    }

    @Test
    void approvalGatedRemovalPreservesEmployeeStatusAndFailedRevocationRetriesWithFreshAttempt() throws Exception {
        User mgr = ensureUser("p22-mgr@technova.example", "P22 Mgr", Role.MANAGER);
        User empUser = ensureUser("p22-emp@technova.example", "P22 Emp", Role.EMPLOYEE);
        Employee emp = ensureEmployee("P22-EMP-1", "P22 Emp", "p22-emp@technova.example", mgr, empUser.getId());

        // Add LEAVER policy requiring approval for Engineering
        Policy leaverApprovalPolicy = new Policy();
        leaverApprovalPolicy.setName("P22 Leaver Approval Policy");
        leaverApprovalPolicy.setTrigger(PolicyTrigger.LEAVER);
        leaverApprovalPolicy.setConditionsJson(objectMapper.writeValueAsString(new PolicyConditions(
                List.of(new PolicyCondition(PolicyField.DEPARTMENT, PolicyOperator.EQ, TextNode.valueOf("Engineering"))),
                List.of()
        )));
        leaverApprovalPolicy.setActionsJson(objectMapper.writeValueAsString(List.of(
                new PolicyAction(PolicyApp.GITHUB, PolicyActionType.REMOVE_FROM_TEAM, java.util.Map.of("team", "p22-team"))
        )));
        leaverApprovalPolicy.setTargetSystem("GITHUB");
        leaverApprovalPolicy.setEntitlementKey("p22-team");
        leaverApprovalPolicy.setRequiresApproval(true);
        leaverApprovalPolicy.setApprover("MANAGER");
        leaverApprovalPolicy.setPriority(1);
        leaverApprovalPolicy.setEnabled(true);
        leaverApprovalPolicy = policyRepository.save(leaverApprovalPolicy);

        try {
            AccessGrant g1 = new AccessGrant();
            g1.setEmployee(emp);
            g1.setTargetSystem(PolicyApp.GITHUB);
            g1.setEntitlementKey("p22-team");
            g1.setStatus(AccessGrantStatus.ACTIVE);
            g1.setGrantedAt(Instant.now());
            g1 = accessGrantRepository.save(g1);

            AccessGrant g2 = new AccessGrant();
            g2.setEmployee(emp);
            g2.setTargetSystem(PolicyApp.DISCORD);
            g2.setEntitlementKey("p22-role");
            g2.setStatus(AccessGrantStatus.ACTIVE);
            g2.setGrantedAt(Instant.now());
            g2 = accessGrantRepository.save(g2);

            String empToken = login("p22-emp@technova.example");
            String mgrToken = login("p22-mgr@technova.example");

            // 1. Employee requests removal -> REQUESTED, approval created with targetGrantId
            mockMvc.perform(post("/api/v1/employee-portal/access/" + g1.getId() + "/remove")
                            .header("Authorization", "Bearer " + empToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.revocationStatus").value("REQUESTED"));

            List<ApprovalRequest> approvals = approvalRequestRepository.findAllByEmployeeIdAndStatus(emp.getId(), ApprovalStatus.PENDING);
            final long g1Id = g1.getId();
            ApprovalRequest g1Approval = approvals.stream()
                    .filter(a -> g1Id == (a.getTargetGrantId() != null ? a.getTargetGrantId() : -1L))
                    .findFirst()
                    .orElseThrow();

            // 2. Manager approves -> g1 becomes QUEUED, task created, Employee stays PROVISIONED
            mockMvc.perform(post("/api/v1/approvals/" + g1Approval.getId() + "/approve")
                            .header("Authorization", "Bearer " + mgrToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"reason\":\"Approved single grant removal\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("APPROVED"));

            AccessGrant g1AfterApprove = accessGrantRepository.findById(g1.getId()).orElseThrow();
            assertThat(g1AfterApprove.getRevocationStatus()).isEqualTo(RevocationOperationStatus.QUEUED);
            assertThat(g1AfterApprove.getRevocationTaskId()).isNotNull();
            assertThat(employeeRepository.findById(emp.getId()).orElseThrow().getStatus())
                    .isEqualTo(EmployeeStatus.PROVISIONED);

            // Repeated approve returns 409 Conflict (no duplicate task)
            mockMvc.perform(post("/api/v1/approvals/" + g1Approval.getId() + "/approve")
                            .header("Authorization", "Bearer " + mgrToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"reason\":\"Duplicate approve\"}"))
                    .andExpect(status().isConflict());

            // 3. Employee requests removal for g2 -> Manager rejects -> g2 stays ACTIVE, revocationStatus=NONE, Employee stays PROVISIONED
            mockMvc.perform(post("/api/v1/employee-portal/access/" + g2.getId() + "/remove")
                            .header("Authorization", "Bearer " + empToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.revocationStatus").value("REQUESTED"));

            final long g2Id = g2.getId();
            ApprovalRequest g2Approval = approvalRequestRepository.findAllByEmployeeIdAndStatus(emp.getId(), ApprovalStatus.PENDING).stream()
                    .filter(a -> g2Id == (a.getTargetGrantId() != null ? a.getTargetGrantId() : -1L))
                    .findFirst()
                    .orElseThrow();

            mockMvc.perform(post("/api/v1/approvals/" + g2Approval.getId() + "/reject")
                            .header("Authorization", "Bearer " + mgrToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"reason\":\"Still needed\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("REJECTED"));

            AccessGrant g2AfterReject = accessGrantRepository.findById(g2.getId()).orElseThrow();
            assertThat(g2AfterReject.getStatus()).isEqualTo(AccessGrantStatus.ACTIVE);
            assertThat(g2AfterReject.getRevocationStatus()).isEqualTo(RevocationOperationStatus.NONE);
            assertThat(employeeRepository.findById(emp.getId()).orElseThrow().getStatus())
                    .isEqualTo(EmployeeStatus.PROVISIONED);

            // 4. Simulate DEAD task on g1 -> revocationStatus=FAILED -> Manager re-initiates -> fresh task & attempt=2
            ProvisioningTask firstTask = provisioningTaskRepository.findById(g1AfterApprove.getRevocationTaskId()).orElseThrow();
            firstTask.setStatus(ProvisioningTaskStatus.DEAD);
            firstTask.setErrorCode("SIMULATED_FAIL");
            provisioningTaskRepository.save(firstTask);
            accessGrantService.onTaskFailed(firstTask, emp, true);

            AccessGrant g1Failed = accessGrantRepository.findById(g1.getId()).orElseThrow();
            assertThat(g1Failed.getRevocationStatus()).isEqualTo(RevocationOperationStatus.FAILED);

            mockMvc.perform(post("/api/v1/grants/" + g1.getId() + "/revoke")
                            .header("Authorization", "Bearer " + mgrToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"reason\":\"Retry after failure\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.revocationStatus").value("QUEUED"))
                    .andExpect(jsonPath("$.revocationAttempt").value(2));

            AccessGrant g1Retried = accessGrantRepository.findById(g1.getId()).orElseThrow();
            assertThat(g1Retried.getRevocationTaskId()).isNotEqualTo(firstTask.getId());
        } finally {
            policyRepository.deleteById(leaverApprovalPolicy.getId());
        }
    }

    @Test
    void declineRestoresEmployeeStatusWhenNoOtherTasksRemainAndPreservesWhenOtherWorkRemains() throws Exception {
        User mgr = ensureUser("p22-mgr2@technova.example", "P22 Mgr 2", Role.MANAGER);
        User empUser = ensureUser("p22-emp2@technova.example", "P22 Emp 2", Role.EMPLOYEE);
        Employee emp = ensureEmployee("P22-EMP-2", "P22 Emp 2", "p22-emp2@technova.example", mgr, empUser.getId());
        emp.setStatus(EmployeeStatus.PROVISIONING);
        emp = employeeRepository.save(emp);

        AccessGrant activeGrant = new AccessGrant();
        activeGrant.setEmployee(emp);
        activeGrant.setTargetSystem(PolicyApp.GITHUB);
        activeGrant.setEntitlementKey("p22-existing");
        activeGrant.setStatus(AccessGrantStatus.ACTIVE);
        activeGrant.setGrantedAt(Instant.now());
        accessGrantRepository.save(activeGrant);

        String empToken = login("p22-emp2@technova.example");

        ApprovalRequest req1 = new ApprovalRequest();
        req1.setEmployee(emp);
        req1.setRequestedByUser(empUser);
        req1.setApproverUser(mgr);
        req1.setLifecycleAction(PolicyTrigger.MOVER);
        req1.setStatus(ApprovalStatus.APPROVED);
        req1.setPlanVersion(1L);
        req1 = approvalRequestRepository.save(req1);

        ProvisioningTask t1 = new ProvisioningTask();
        t1.setEmployee(emp);
        t1.setApprovalRequest(req1);
        t1.setTargetSystem(PolicyApp.SLACK);
        t1.setOperation(PolicyActionType.ADD_TO_TEAM);
        t1.setEntitlementKey("p22-slack-1");
        t1.setPlanVersion(1L);
        t1.setIdempotencyKey("p22-decline-t1-" + req1.getId());
        t1.setStatus(ProvisioningTaskStatus.PENDING);
        provisioningTaskRepository.save(t1);

        ApprovalRequest req2 = new ApprovalRequest();
        req2.setEmployee(emp);
        req2.setRequestedByUser(empUser);
        req2.setApproverUser(mgr);
        req2.setLifecycleAction(PolicyTrigger.MOVER);
        req2.setStatus(ApprovalStatus.APPROVED);
        req2.setPlanVersion(2L);
        req2 = approvalRequestRepository.save(req2);

        ProvisioningTask t2 = new ProvisioningTask();
        t2.setEmployee(emp);
        t2.setApprovalRequest(req2);
        t2.setTargetSystem(PolicyApp.DISCORD);
        t2.setOperation(PolicyActionType.ASSIGN_ROLE);
        t2.setEntitlementKey("p22-discord-2");
        t2.setPlanVersion(2L);
        t2.setIdempotencyKey("p22-decline-t2-" + req2.getId());
        t2.setStatus(ProvisioningTaskStatus.PENDING);
        t2 = provisioningTaskRepository.save(t2);

        // Decline req1 while t2 is still PENDING -> status remains PROVISIONING
        mockMvc.perform(post("/api/v1/employee-portal/requests/" + req1.getId() + "/decline")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DECLINED"));
        assertThat(employeeRepository.findById(emp.getId()).orElseThrow().getStatus())
                .isEqualTo(EmployeeStatus.PROVISIONING);

        // Decline req2 -> no active tasks remain -> restores PROVISIONED (because activeGrant exists)
        mockMvc.perform(post("/api/v1/employee-portal/requests/" + req2.getId() + "/decline")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DECLINED"));
        assertThat(employeeRepository.findById(emp.getId()).orElseThrow().getStatus())
                .isEqualTo(EmployeeStatus.PROVISIONED);
    }
}
