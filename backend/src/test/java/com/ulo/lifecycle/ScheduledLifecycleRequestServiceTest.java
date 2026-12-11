package com.ulo.lifecycle;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import com.ulo.approvals.ApprovalRequest;
import com.ulo.approvals.ApprovalRequestRepository;
import com.ulo.approvals.ApprovalResponse;
import com.ulo.approvals.ApprovalService;
import com.ulo.approvals.ApprovalStatus;
import com.ulo.audit.AuditLog;
import com.ulo.audit.AuditLogRepository;
import com.ulo.auth.UserPrincipal;
import com.ulo.common.exception.ForbiddenException;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.grants.AccessGrantRepository;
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
import com.ulo.provisioning.ProvisioningTaskRepository;
import com.ulo.residue.ResidueFindingRepository;
import com.ulo.users.AccountSecurityStatus;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("local")
class ScheduledLifecycleRequestServiceTest {

    @Autowired
    private ScheduledLifecycleRequestService generatorService;
    @Autowired
    private RequestGeneratorProperties props;
    @Autowired
    private ScheduledRequestWindowRepository windowRepository;
    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PolicyRepository policyRepository;
    @Autowired
    private ApprovalRequestRepository approvalRequestRepository;
    @Autowired
    private ApprovalService approvalService;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private AuditLogRepository auditLogRepository;
    @Autowired
    private ProvisioningTaskRepository provisioningTaskRepository;
    @Autowired
    private AccessGrantRepository accessGrantRepository;
    @Autowired
    private ResidueFindingRepository residueFindingRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private ObjectMapper objectMapper;

    private User hrAdmin;
    private User managerA;
    private User managerB;

    @BeforeEach
    void setUp() {
        windowRepository.deleteAll();
        notificationRepository.deleteAll();
        residueFindingRepository.deleteAll();
        provisioningTaskRepository.deleteAll();
        accessGrantRepository.deleteAll();
        approvalRequestRepository.deleteAll();
        employeeRepository.deleteAll();
        policyRepository.deleteAll();
        userRepository.deleteAll();

        props.setEnabled(false);
        props.setInterval(Duration.ofHours(1));
        props.setRandomDelay(Duration.ofMinutes(50));
        props.setMinPerWindow(1);
        props.setMaxPerWindow(1);
        props.setAllowedTriggers(List.of(PolicyTrigger.JOINER, PolicyTrigger.MOVER, PolicyTrigger.LEAVER));
        props.setTimeZone("UTC");

        hrAdmin = saveUser("hr.sched@technova.dev", "Kavya Menon", Role.HR_ADMIN);
        managerA = saveUser("mgr.a@technova.dev", "Rohit Shah", Role.MANAGER);
        managerB = saveUser("mgr.b@technova.dev", "Ananya Rao", Role.MANAGER);
    }

    @Test
    void disabledByDefaultCreatesNoWindowsOrRequests() {
        createEmployee("Aarav Sharma", "aarav.sched@technova.dev", managerA, EmployeeStatus.DRAFT);
        createJoinerPolicy(true);

        Optional<ScheduledRequestWindow> result = generatorService.tick(Instant.parse("2026-12-11T09:10:00Z"));

        assertThat(result).isEmpty();
        assertThat(windowRepository.count()).isZero();
        assertThat(approvalRequestRepository.count()).isZero();
    }

    @Test
    void generatesAtMostOnePendingApprovalPerWindowWithRandomDelayAndNotifiesAdminAndManager() {
        Employee emp = createEmployee("Aarav Sharma", "aarav.sched@technova.dev", managerA, EmployeeStatus.DRAFT);
        createJoinerPolicy(true);
        props.setEnabled(true);

        Instant windowStart = Instant.parse("2026-12-11T09:00:00Z");
        Optional<ScheduledRequestWindow> plannedOpt = generatorService.tick(windowStart);
        assertThat(plannedOpt).isPresent();
        ScheduledRequestWindow planned = plannedOpt.get();
        assertThat(planned.getScheduledExecuteAt())
                .isAfterOrEqualTo(windowStart)
                .isBeforeOrEqualTo(windowStart.plus(Duration.ofMinutes(50)));

        // Execute at or after windowEnd so it is guaranteed >= scheduledExecuteAt inside the same hour
        Instant execAt = Instant.parse("2026-12-11T09:55:00Z");
        ScheduledRequestWindow executed = generatorService.tick(execAt).orElseThrow();
        assertThat(executed.getStatus()).isEqualTo("COMPLETED");
        assertThat(executed.getSelectedEmployeeId()).isEqualTo(emp.getId());
        assertThat(executed.getSelectedTrigger()).startsWith("ACCESS:");
        assertThat(executed.getApprovalRequestId()).isNotNull();

        // Repeated tick in the same window (restart simulation) must NOT create a second request
        generatorService.tick(Instant.parse("2026-12-11T09:59:00Z"));
        assertThat(approvalRequestRepository.count()).isEqualTo(1);
        assertThat(provisioningTaskRepository.count()).isZero();

        ApprovalRequest approval = approvalRequestRepository.findById(executed.getApprovalRequestId()).orElseThrow();
        assertThat(approval.getStatus()).isEqualTo(ApprovalStatus.PENDING);

        // Manager A and HR_ADMIN see the request; Manager B does not
        UserPrincipal hrPrincipal = new UserPrincipal(hrAdmin.getId(), hrAdmin.getEmail(), hrAdmin.getName(), Role.HR_ADMIN);
        UserPrincipal mgrAPrincipal = new UserPrincipal(managerA.getId(), managerA.getEmail(), managerA.getName(), Role.MANAGER);
        UserPrincipal mgrBPrincipal = new UserPrincipal(managerB.getId(), managerB.getEmail(), managerB.getName(), Role.MANAGER);

        List<ApprovalResponse> hrList = approvalService.listApprovals(ApprovalStatus.PENDING, hrPrincipal);
        List<ApprovalResponse> mgrAList = approvalService.listApprovals(ApprovalStatus.PENDING, mgrAPrincipal);
        List<ApprovalResponse> mgrBList = approvalService.listApprovals(ApprovalStatus.PENDING, mgrBPrincipal);

        assertThat(hrList).hasSize(1);
        assertThat(mgrAList).hasSize(1);
        assertThat(mgrBList).isEmpty();
        assertThatThrownBy(() -> approvalService.getApproval(approval.getId(), mgrBPrincipal))
                .isInstanceOf(ForbiddenException.class);

        // Notifications persisted for both Manager A and HR_ADMIN
        assertThat(notificationRepository.countByRecipientUserIdAndReadFalse(managerA.getId())).isEqualTo(1);
        assertThat(notificationRepository.countByRecipientUserIdAndReadFalse(hrAdmin.getId())).isEqualTo(1);

        // Audit records persisted
        List<AuditLog> audits = auditLogRepository.findAll();
        assertThat(audits).extracting(AuditLog::getAction)
                .contains("APPROVAL_REQUESTED", "SCHEDULED_REQUEST_GENERATED");
    }

    @Test
    void generatesFourToFiveRequestsPerHourlyWindowAcrossDistinctEmployees() {
        createEmployee("Arun Kumar", "arun.multi@technova.dev", managerA, EmployeeStatus.PROVISIONED);
        createEmployee("Divya S", "divya.multi@technova.dev", managerA, EmployeeStatus.PROVISIONED);
        createEmployee("Rahul Kumar", "rahul.multi@technova.dev", managerA, EmployeeStatus.PROVISIONED);
        createEmployee("Meera Nair", "meera.multi@technova.dev", managerA, EmployeeStatus.PROVISIONED);
        createEmployee("Karthik R", "karthik.multi@technova.dev", managerA, EmployeeStatus.PROVISIONED);
        createEmployee("Priya N", "priya.multi@technova.dev", managerA, EmployeeStatus.PROVISIONED);
        createJoinerPolicy(true);

        props.setEnabled(true);
        props.setMinPerWindow(4);
        props.setMaxPerWindow(5);
        props.setRandomDelay(Duration.ofMinutes(55));

        Instant windowStart = Instant.parse("2026-12-11T14:00:00Z");
        generatorService.tick(windowStart);

        List<ScheduledRequestWindow> plannedSlots = windowRepository.findAllByWindowBucketOrderBySlotIndexAsc("2026-12-11T14@UTC");
        assertThat(plannedSlots).hasSizeBetween(4, 5);
        assertThat(plannedSlots).allSatisfy(slot -> assertThat(slot.getScheduledExecuteAt())
                .isAfterOrEqualTo(windowStart)
                .isBeforeOrEqualTo(windowStart.plus(Duration.ofMinutes(55))));

        Instant endOfWindow = Instant.parse("2026-12-11T14:58:00Z");
        for (int i = 0; i < plannedSlots.size() + 2; i++) {
            generatorService.tick(endOfWindow);
        }

        List<ApprovalRequest> createdApprovals = approvalRequestRepository.findAll();
        assertThat(createdApprovals).hasSize(plannedSlots.size());
        assertThat(createdApprovals).extracting(a -> a.getEmployee().getId())
                .doesNotHaveDuplicates();
        assertThat(createdApprovals).allSatisfy(a -> assertThat(a.getStatus()).isEqualTo(ApprovalStatus.PENDING));
        assertThat(windowRepository.findAllByWindowBucketOrderBySlotIndexAsc("2026-12-11T14@UTC"))
                .filteredOn(w -> "COMPLETED".equals(w.getStatus()))
                .allSatisfy(w -> assertThat(w.getSelectedTrigger()).startsWith("ACCESS:"));
    }

    @Test
    void enforces48HourExpiryAndPreventsApprovalAfterOverdueExpiration() {
        createEmployee("Surya Prakash", "surya.exp@technova.dev", managerA, EmployeeStatus.DRAFT);
        createJoinerPolicy(true);
        props.setEnabled(true);
        props.setRandomDelay(Duration.ZERO);

        Instant createdAt = Instant.parse("2026-12-11T15:05:00Z");
        ScheduledRequestWindow executed = generatorService.tick(createdAt).orElseThrow();
        ApprovalRequest approval = approvalRequestRepository.findById(executed.getApprovalRequestId()).orElseThrow();

        long hoursUntilExpiry = Duration.between(approval.getCreatedAt(), approval.getExpiresAt()).toHours();
        assertThat(hoursUntilExpiry).isBetween(47L, 48L);

        int expired = approvalService.expireOverduePendingRequests(approval.getExpiresAt().plus(1, ChronoUnit.MINUTES));
        assertThat(expired).isEqualTo(1);

        ApprovalRequest persisted = approvalRequestRepository.findById(approval.getId()).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(ApprovalStatus.EXPIRED);
        assertThat(auditLogRepository.findAll()).extracting(AuditLog::getAction).contains("APPROVAL_EXPIRED");

        UserPrincipal mgrAPrincipal = new UserPrincipal(managerA.getId(), managerA.getEmail(), managerA.getName(), Role.MANAGER);
        assertThatThrownBy(() -> approvalService.approve(approval.getId(), null, mgrAPrincipal))
                .isInstanceOf(com.ulo.common.exception.ConflictException.class);
    }

    @Test
    void concurrentExecutionsInSameWindowCreateOnlyOneRequest() throws Exception {
        createEmployee("Divya S", "divya.sched@technova.dev", managerA, EmployeeStatus.DRAFT);
        createEmployee("Rohan Verma", "rohan.sched@technova.dev", managerA, EmployeeStatus.DRAFT);
        createJoinerPolicy(true);
        props.setEnabled(true);
        props.setRandomDelay(Duration.ZERO);

        Instant now = Instant.parse("2026-12-11T10:05:00Z");
        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch ready = new CountDownLatch(4);
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Callable<Optional<ScheduledRequestWindow>>> tasks = java.util.stream.IntStream.range(0, 4)
                    .mapToObj(i -> (Callable<Optional<ScheduledRequestWindow>>) () -> {
                        ready.countDown();
                        go.await();
                        return generatorService.tick(now);
                    })
                    .toList();
            List<Future<Optional<ScheduledRequestWindow>>> futures = tasks.stream().map(pool::submit).toList();
            ready.await();
            go.countDown();
            for (Future<Optional<ScheduledRequestWindow>> f : futures) {
                f.get();
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(windowRepository.count()).isEqualTo(1);
        assertThat(approvalRequestRepository.count()).isEqualTo(1);
    }

    @Test
    void skipsWhenNoEligibleEmployeesOrNoEnabledPolicies() {
        // Suspended or REVOKED employees are ineligible
        Employee suspended = createEmployee("Blocked User", "blocked.sched@technova.dev", managerA, EmployeeStatus.DRAFT);
        suspended.setAccountSecurityStatus(AccountSecurityStatus.SUSPENDED);
        employeeRepository.save(suspended);
        createJoinerPolicy(true);

        props.setEnabled(true);
        props.setRandomDelay(Duration.ZERO);

        ScheduledRequestWindow w1 = generatorService.tick(Instant.parse("2026-12-11T11:05:00Z")).orElseThrow();
        assertThat(w1.getStatus()).isEqualTo("SKIPPED");
        assertThat(approvalRequestRepository.count()).isZero();

        // Now add an eligible employee, but disable all policies
        createEmployee("Eligible User", "eligible.sched@technova.dev", managerA, EmployeeStatus.DRAFT);
        policyRepository.findAll().forEach(p -> {
            p.setEnabled(false);
            policyRepository.save(p);
        });

        ScheduledRequestWindow w2 = generatorService.tick(Instant.parse("2026-12-11T12:05:00Z")).orElseThrow();
        assertThat(w2.getStatus()).isEqualTo("SKIPPED");
        assertThat(approvalRequestRepository.count()).isZero();
    }

    private User saveUser(String email, String name, Role role) {
        User u = new User();
        u.setEmail(email);
        u.setName(name);
        u.setRole(role);
        u.setPasswordHash(passwordEncoder.encode("Pass@12345"));
        u.setActive(true);
        return userRepository.save(u);
    }

    private Employee createEmployee(String name, String email, User manager, EmployeeStatus status) {
        Employee e = new Employee();
        e.setName(name);
        e.setEmail(email);
        e.setDepartment("Engineering");
        e.setJobRole("Software Engineer");
        e.setEmploymentType(EmploymentType.FULL_TIME);
        e.setLocation("Bengaluru");
        e.setManager(manager);
        e.setStatus(status);
        e.setAccountSecurityStatus(AccountSecurityStatus.ACTIVE);
        return employeeRepository.save(e);
    }

    private Policy createJoinerPolicy(boolean enabled) {
        Policy p = new Policy();
        p.setName("Engineering Joiner GitHub");
        p.setTrigger(PolicyTrigger.JOINER);
        try {
            p.setConditionsJson(objectMapper.writeValueAsString(new PolicyConditions(
                    List.of(new PolicyCondition(PolicyField.DEPARTMENT, PolicyOperator.EQ, TextNode.valueOf("Engineering"))),
                    List.of()
            )));
            p.setActionsJson(objectMapper.writeValueAsString(
                    List.of(new PolicyAction(PolicyApp.GITHUB, PolicyActionType.ADD_TO_TEAM, Map.of("team", "eng-core")))
            ));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
        p.setTargetSystem(PolicyApp.GITHUB.name());
        p.setEntitlementKey("eng-core");
        p.setRequiresApproval(true);
        p.setApprover("MANAGER");
        p.setPriority(10);
        p.setEnabled(enabled);
        return policyRepository.save(p);
    }
}
