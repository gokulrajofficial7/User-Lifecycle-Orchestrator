package com.ulo.lifecycle;

import com.ulo.audit.AuditLogRepository;
import com.ulo.common.exception.BadRequestException;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.policies.Policy;
import com.ulo.policies.PolicyAction;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.policies.PolicyCondition;
import com.ulo.policies.PolicyConditions;
import com.ulo.policies.PolicyField;
import com.ulo.policies.PolicyOperator;
import com.ulo.policies.PolicyRepository;
import com.ulo.policies.PolicyRequest;
import com.ulo.policies.PolicyTrigger;
import com.ulo.policies.PolicyValidator;
import com.ulo.provisioning.ProvisioningService;
import com.ulo.provisioning.ProvisioningTask;
import com.ulo.provisioning.ProvisioningTaskRepository;
import com.ulo.provisioning.ProvisioningTaskStatus;
import com.ulo.residue.ReconciliationRun;
import com.ulo.residue.ReconciliationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@TestPropertySource(properties = {
        "ulo.hr-events.hmac-secret=test-hr-webhook-hmac-secret-32-chars!",
        "ulo.hr-events.replay-window-seconds=300",
        "ulo.connectors.simulated-mode=true"
})
class AutomationFirstLifecycleTest {

    private static final String SECRET = "test-hr-webhook-hmac-secret-32-chars!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private HrEventRepository hrEventRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private PolicyRepository policyRepository;
    @Autowired private AccessGrantRepository accessGrantRepository;
    @Autowired private ProvisioningTaskRepository taskRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private ExitDateLifecycleJob exitDateLifecycleJob;
    @Autowired private ProvisioningService provisioningService;
    @Autowired private ReconciliationService reconciliationService;
    @Autowired private PolicyValidator policyValidator;

    @BeforeEach
    void setUp() {
        taskRepository.deleteAll();
        accessGrantRepository.deleteAll();
        hrEventRepository.deleteAll();
        policyRepository.deleteAll();
    }

    @Test
    void rejectsInvalidOrExpiredHmacAndAllowsValidJoinerWithIdempotency() throws Exception {
        saveJoinerEngineeringPolicy("backend-core");

        String body = """
                {
                  "eventId": "hr-join-1001",
                  "employeeId": "TN-9001",
                  "eventType": "JOINER",
                  "name": "Ananya Iyer",
                  "email": "ananya.iyer.auto@technova.dev",
                  "department": "Engineering",
                  "jobRole": "Backend Engineer",
                  "employmentType": "FULL_TIME",
                  "location": "Bengaluru",
                  "githubUsername": "ananya-dev",
                  "source": "HRIS"
                }
                """;
        String nowTs = String.valueOf(Instant.now().getEpochSecond());

        // Missing / invalid HMAC -> 401
        mockMvc.perform(post("/api/v1/integrations/hr/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-ULO-Timestamp", nowTs)
                        .header("X-ULO-Signature", "deadbeef")
                        .content(body))
                .andExpect(status().isUnauthorized());
        assertThat(hrEventRepository.count()).isZero();

        // Expired timestamp -> 401
        String staleTs = String.valueOf(Instant.now().minusSeconds(600).getEpochSecond());
        String staleSig = HrWebhookSignatureVerifier.computeSignatureHex(SECRET, staleTs, body.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(post("/api/v1/integrations/hr/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-ULO-Timestamp", staleTs)
                        .header("X-ULO-Signature", staleSig)
                        .content(body))
                .andExpect(status().isUnauthorized());

        // Valid HMAC -> 200 PROCESSED
        String validSig = HrWebhookSignatureVerifier.computeSignatureHex(SECRET, nowTs, body.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(post("/api/v1/integrations/hr/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-ULO-Timestamp", nowTs)
                        .header("X-ULO-Signature", "sha256=" + validSig)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(true))
                .andExpect(jsonPath("$.duplicate").value(false))
                .andExpect(jsonPath("$.status").value("PROCESSED"));

        Employee saved = employeeRepository.findByEmployeeCodeIgnoreCase("TN-9001").orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(EmployeeStatus.PROVISIONING);

        // Duplicate eventId -> idempotent 200 duplicate=true
        mockMvc.perform(post("/api/v1/integrations/hr/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-ULO-Timestamp", nowTs)
                        .header("X-ULO-Signature", validSig)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(true));

        assertThat(hrEventRepository.count()).isEqualTo(1L);

        // Unauthenticated GET /api/v1/integrations/hr/events -> 401
        mockMvc.perform(get("/api/v1/integrations/hr/events"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void quarantinesUnknownEmployeeOnLeaverAndEnumeratesGrantsWithoutApprovalForKnownEmployee() throws Exception {
        // 1. Unknown employee -> QUARANTINED
        String unknownBody = """
                {
                  "eventId": "hr-leave-unknown-1",
                  "employeeId": "TN-MISSING",
                  "employmentStatus": "TERMINATED",
                  "source": "HRIS"
                }
                """;
        String ts = String.valueOf(Instant.now().getEpochSecond());
        String sig = HrWebhookSignatureVerifier.computeSignatureHex(SECRET, ts, unknownBody.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(post("/api/v1/integrations/hr/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-ULO-Timestamp", ts)
                        .header("X-ULO-Signature", sig)
                        .content(unknownBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(false))
                .andExpect(jsonPath("$.status").value("QUARANTINED"));

        // 2. Known employee with ACTIVE grant + LEAVER policy that even tries requiresApproval=true
        Policy leaverPolicy = new Policy();
        leaverPolicy.setName("Leaver Auto");
        leaverPolicy.setTrigger(PolicyTrigger.LEAVER);
        leaverPolicy.setTargetSystem("GITHUB");
        leaverPolicy.setEntitlementKey("platform");
        leaverPolicy.setEnabled(true);
        leaverPolicy.setRequiresApproval(true); // Routine LEAVER must NOT block on manager approval
        leaverPolicy.setConditionsJson("{\"all\":[],\"any\":[]}");
        leaverPolicy.setActionsJson("[{\"app\":\"GITHUB\",\"type\":\"REMOVE_FROM_TEAM\",\"params\":{\"team\":\"platform\"}}]");
        policyRepository.save(leaverPolicy);

        Employee emp = saveEmployee("TN-9002", "rahul.auto@technova.dev", EmployeeStatus.PROVISIONED, null);
        AccessGrant extraGrant = new AccessGrant();
        extraGrant.setEmployee(emp);
        extraGrant.setTargetSystem(PolicyApp.DISCORD);
        extraGrant.setEntitlementKey("dev-role");
        extraGrant.setStatus(AccessGrantStatus.PENDING_USER);
        accessGrantRepository.save(extraGrant);

        String leaveBody = """
                {
                  "eventId": "hr-leave-9002",
                  "employeeId": "TN-9002",
                  "employmentStatus": "TERMINATED",
                  "source": "HRIS"
                }
                """;
        String leaveSig = HrWebhookSignatureVerifier.computeSignatureHex(SECRET, ts, leaveBody.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(post("/api/v1/integrations/hr/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-ULO-Timestamp", ts)
                        .header("X-ULO-Signature", leaveSig)
                        .content(leaveBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(true))
                .andExpect(jsonPath("$.status").value("PROCESSED"));

        Employee updated = employeeRepository.findById(emp.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(EmployeeStatus.AUTO_REVOKING);
        assertThat(updated.getRevocationDueAt()).isNotNull();

        List<ProvisioningTask> tasks = taskRepository.findAllByEmployeeIdOrderByCreatedAtDesc(emp.getId());
        assertThat(tasks).hasSize(2); // Both GitHub policy action and enumerated Discord PENDING_USER grant
        assertThat(tasks).extracting(ProvisioningTask::getOperation)
                .containsExactlyInAnyOrder(PolicyActionType.REMOVE_FROM_TEAM, PolicyActionType.REMOVE_ROLE);
    }

    @Test
    void exitDateSchedulerProcessesDueEmployeesOnceAndIgnoresFutureDates() {
        Employee futureEmp = saveEmployee("TN-9003", "future@technova.dev", EmployeeStatus.PROVISIONED, LocalDate.now().plusDays(5));
        Employee dueEmp = saveEmployee("TN-9004", "due@technova.dev", EmployeeStatus.PROVISIONED, LocalDate.now().minusDays(1));

        exitDateLifecycleJob.processDueExitDates();

        assertThat(employeeRepository.findById(futureEmp.getId()).orElseThrow().getStatus())
                .isEqualTo(EmployeeStatus.PROVISIONED);
        assertThat(employeeRepository.findById(dueEmp.getId()).orElseThrow().getStatus())
                .isEqualTo(EmployeeStatus.REVOKED); // 0 grants -> finalized directly via EmployeeStatusService
        assertThat(hrEventRepository.existsByEventId("exit-date:" + dueEmp.getId() + ":" + dueEmp.getExpiryDate()))
                .isTrue();

        // Repeat run is idempotent
        long eventCount = hrEventRepository.count();
        exitDateLifecycleJob.processDueExitDates();
        assertThat(hrEventRepository.count()).isEqualTo(eventCount);
    }

    @Test
    void recoversExpiredRunningLeasesAndRecordsReconciliationRun() {
        Employee emp = saveEmployee("TN-9005", "lease@technova.dev", EmployeeStatus.AUTO_REVOKING, null);
        emp.setPlanVersion(1L);
        employeeRepository.save(emp);

        ProvisioningTask stuck = new ProvisioningTask();
        stuck.setEmployee(emp);
        stuck.setTargetSystem(PolicyApp.GITHUB);
        stuck.setOperation(PolicyActionType.REMOVE_FROM_TEAM);
        stuck.setEntitlementKey("core");
        stuck.setStatus(ProvisioningTaskStatus.RUNNING);
        stuck.setAttemptCount(1);
        stuck.setMaxAttempts(3);
        stuck.setPlanVersion(1L);
        stuck.setIdempotencyKey("emp:" + emp.getId() + ":v1:GITHUB:REMOVE_FROM_TEAM:core");
        stuck.setLockedUntil(Instant.now().minusSeconds(60));
        ProvisioningTask savedTask = taskRepository.save(stuck);

        ReconciliationRun run = reconciliationService.runReconciliation("MANUAL", "hr@technova.dev");
        assertThat(run.getExpiredLeasesRecovered()).isEqualTo(1);

        ProvisioningTask recovered = taskRepository.findById(savedTask.getId()).orElseThrow();
        assertThat(recovered.getStatus()).isEqualTo(ProvisioningTaskStatus.FAILED_RETRYING);
        assertThat(recovered.getLockedUntil()).isNull();
        assertThat(recovered.getErrorCode()).isEqualTo("LEASE_EXPIRED");
    }

    @Test
    void moverDesiredStateDiffRevokesRemovedAndProvisionsAdded() throws Exception {
        saveJoinerEngineeringPolicy("core-eng");

        Policy moverPolicy = new Policy();
        moverPolicy.setName("Mover SRE");
        moverPolicy.setTrigger(PolicyTrigger.MOVER);
        moverPolicy.setTargetSystem("GITHUB");
        moverPolicy.setEntitlementKey("sre-oncall");
        moverPolicy.setEnabled(true);
        moverPolicy.setRequiresApproval(false);
        moverPolicy.setConditionsJson("{\"all\":[{\"field\":\"department\",\"op\":\"EQ\",\"value\":\"Platform\"}],\"any\":[]}");
        moverPolicy.setActionsJson("[{\"app\":\"GITHUB\",\"type\":\"ADD_TO_TEAM\",\"params\":{\"team\":\"sre-oncall\"}}]");
        policyRepository.save(moverPolicy);

        Employee emp = saveEmployee("TN-9006", "mover.diff@technova.dev", EmployeeStatus.PROVISIONED, null);
        AccessGrant oldGrant = new AccessGrant();
        oldGrant.setEmployee(emp);
        oldGrant.setTargetSystem(PolicyApp.GITHUB);
        oldGrant.setEntitlementKey("core-eng");
        oldGrant.setStatus(AccessGrantStatus.ACTIVE);
        accessGrantRepository.save(oldGrant);

        String moverBody = """
                {
                  "eventId": "hr-mover-9006",
                  "employeeId": "TN-9006",
                  "eventType": "MOVER",
                  "department": "Platform",
                  "jobRole": "SRE",
                  "source": "HRIS"
                }
                """;
        String ts = String.valueOf(Instant.now().getEpochSecond());
        String sig = HrWebhookSignatureVerifier.computeSignatureHex(SECRET, ts, moverBody.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(post("/api/v1/integrations/hr/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-ULO-Timestamp", ts)
                        .header("X-ULO-Signature", sig)
                        .content(moverBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(true))
                .andExpect(jsonPath("$.status").value("PROCESSED"));

        List<ProvisioningTask> tasks = taskRepository.findAllByEmployeeIdOrderByCreatedAtDesc(emp.getId());
        assertThat(tasks).extracting(ProvisioningTask::getOperation)
                .containsExactlyInAnyOrder(PolicyActionType.REMOVE_FROM_TEAM, PolicyActionType.ADD_TO_TEAM);
    }

    @Test
    void policyValidatorRejectsUnconditionalJoinerAndLeaverActionsInMover() {
        PolicyRequest unconditionalJoiner = new PolicyRequest(
                "Bad Joiner",
                PolicyTrigger.JOINER,
                new PolicyConditions(List.of(), List.of()),
                List.of(new PolicyAction(PolicyApp.GITHUB, PolicyActionType.ADD_TO_TEAM, Map.of("team", "eng"))),
                false,
                null,
                null,
                1,
                true,
                null
        );
        assertThatThrownBy(() -> policyValidator.validate(unconditionalJoiner))
                .isInstanceOf(BadRequestException.class);

        PolicyRequest revokeInMover = new PolicyRequest(
                "Bad Mover",
                PolicyTrigger.MOVER,
                new PolicyConditions(List.of(new PolicyCondition(PolicyField.DEPARTMENT, PolicyOperator.EQ, objectMapper.valueToTree("Engineering"))), List.of()),
                List.of(new PolicyAction(PolicyApp.GITHUB, PolicyActionType.REMOVE_FROM_TEAM, Map.of("team", "eng"))),
                false,
                null,
                null,
                1,
                true,
                null
        );
        assertThatThrownBy(() -> policyValidator.validate(revokeInMover))
                .isInstanceOf(BadRequestException.class);
    }

    private Employee saveEmployee(String code, String email, EmployeeStatus status, LocalDate expiryDate) {
        Employee e = new Employee();
        e.setEmployeeCode(code);
        e.setName("Test " + code);
        e.setEmail(email);
        e.setDepartment("Engineering");
        e.setJobRole("Engineer");
        e.setEmploymentType(EmploymentType.FULL_TIME);
        e.setStatus(status);
        e.setExpiryDate(expiryDate);
        e.setEndDate(expiryDate);
        return employeeRepository.save(e);
    }

    private void saveJoinerEngineeringPolicy(String team) {
        Policy p = new Policy();
        p.setName("Joiner Eng");
        p.setTrigger(PolicyTrigger.JOINER);
        p.setTargetSystem("GITHUB");
        p.setEntitlementKey(team);
        p.setEnabled(true);
        p.setRequiresApproval(false);
        p.setConditionsJson("{\"all\":[{\"field\":\"department\",\"op\":\"EQ\",\"value\":\"Engineering\"}],\"any\":[]}");
        p.setActionsJson("[{\"app\":\"GITHUB\",\"type\":\"ADD_TO_TEAM\",\"params\":{\"team\":\"" + team + "\"}}]");
        policyRepository.save(p);
    }
}
